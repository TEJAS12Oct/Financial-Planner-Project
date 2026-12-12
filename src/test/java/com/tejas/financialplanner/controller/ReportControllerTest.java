package com.tejas.financialplanner.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.exception.PdfGenerationException;
import com.tejas.financialplanner.entity.FinancialPlannerReport;
import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.service.report.ReportFixtures;
import com.tejas.financialplanner.service.report.ReportPdfJob;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.service.report.ReportService;
import com.tejas.financialplanner.security.ReportSigner;
import com.tejas.financialplanner.exception.StorageException;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Report endpoints through the real filter chain, with the service mocked. Synthetic data only. */
@Import(WebTestConfig.class)
@WebMvcTest(ReportController.class)
class ReportControllerTest {

    private static final String API = "/api/tejas-financial-planner";
    private static final String KEY = "reports/20261212_report-7_abc_Financial_Planning_Report.pdf";
    private static final FinancialPlannerRequest REQUEST = ReportFixtures.marriedRequest();
    private static final PlanningResponse PLANNING = ReportFixtures.planning(REQUEST);
    private static final byte[] CALC_JSON = "{\"calc\":1}".getBytes();

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ReportSigner signer;
    @MockitoBean
    private ReportRequests requests;
    @MockitoBean
    private ReportService service;
    @MockitoBean
    private ReportPdfJob pdfJob;

    @BeforeEach
    void setUp() throws Exception {
        when(requests.read(any())).thenReturn(REQUEST);
        when(service.createRequest(anyLong(), any(), any(), anyString())).thenReturn(report(null));
        when(service.calculate(any())).thenReturn(new ReportService.Calculation(PLANNING, CALC_JSON));
    }

    // ---- /report-json ----

    @Test
    void reportJsonReturnsTheStructuredResponseAndStartsThePdfJob() throws Exception {
        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.response_type").value("structured_json"))
                .andExpect(jsonPath("$.success").value(true));

        verify(service).createRequest(eq(5L), eq(REQUEST), any(), eq("report_json"));
        verify(service).completeStructured(eq(7L), eq(REQUEST), eq(PLANNING), eq(CALC_JSON), any());
        verify(pdfJob).run(7L);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"NULL,X-User-ID header is required",
        "abc,X-User-ID must be a valid positive integer", "0,X-User-ID must be a valid positive integer",
        "-3,X-User-ID must be a valid positive integer"})
    void reportJsonNeedsAValidUserId(String userId, String message) throws Exception {
        MockHttpServletRequestBuilder request = withAuth(post(API + "/report-json")).content("{}");
        if (userId != null) {
            request.header("X-User-ID", userId);
        }
        mvc.perform(request).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_USER_ID"))
                .andExpect(jsonPath("$.message").value(message));
    }

    @Test
    void invalidRequestsReturnValidationErrors() throws Exception {
        when(requests.read(any())).thenThrow(new ReportRequests.InvalidRequestException("monthly_income is required"));

        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VAL_001"))
                .andExpect(jsonPath("$.message").value("monthly_income is required"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.data").doesNotExist());
    }

    @Test
    void requestsWithoutTheApiKeyAreRejected() throws Exception {
        mvc.perform(post(API + "/report-json").header("X-User-ID", "5").content("{}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_401"))
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    @Test
    void storeFailureBeforePlanningIs500() throws Exception {
        when(service.createRequest(anyLong(), any(), any(), anyString())).thenThrow(new IllegalStateException("db"));

        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_STORAGE_ERROR"))
                .andExpect(jsonPath("$.message").value("Unable to store the financial planner request"));
    }

    @Test
    void planningFailureIsRecordedAndClassified() throws Exception {
        when(service.calculate(any())).thenThrow(new PlanningException(
                "calculate Tejas financial plan: score engine failed"));
        doThrow(new IllegalStateException("db")).when(service).markFailed(anyLong(), anyString(), anyString(),
                isNull());

        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_CALC_001"))
                .andExpect(jsonPath("$.data.report_id").value(7))
                .andExpect(jsonPath("$.data.failed_module").value("score_engine"));
        verify(service).markFailed(7L, "calculation_failed", "calculate Tejas financial plan: score engine failed",
                null);
    }

    @Test
    void pdfFlavouredPlanningFailureIsMarkedAsPdfFailure() throws Exception {
        when(service.calculate(any())).thenThrow(new PlanningException("pdf generation: x"));

        mvc.perform(withAuth(post(API + "/report-pdf-direct")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_REPORT_001"));
        verify(service).markFailed(7L, "pdf_generation_failed", "pdf generation: x", null);
    }

    @Test
    void completeFailureIs500() throws Exception {
        when(service.completeStructured(anyLong(), any(), any(), any(), any()))
                .thenThrow(new IllegalStateException("db"));

        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("Structured report was generated but could not be stored"));
    }

    @Test
    void fullJobQueueIsRecordedButTheResponseStillSucceeds() throws Exception {
        doThrow(new TaskRejectedException("full")).when(pdfJob).run(7L);

        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isOk());
        verify(service).markPdfNotQueued(7L);
    }

    @Test
    void unexpectedErrorsHideTheirDetails() throws Exception {
        when(requests.read(any())).thenThrow(new IllegalArgumentException("secret detail"));

        mvc.perform(withAuth(post(API + "/report-json")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_INTERNAL_500"))
                .andExpect(jsonPath("$.message").value("An unexpected internal error occurred"));
    }

    // ---- /report-pdf-direct ----

    @Test
    void directPdfReturnsASignedLink() throws Exception {
        when(service.renderPdf(PLANNING)).thenReturn(new byte[] {1});
        FinancialPlannerReport done = report(KEY);
        done.setPdfStatus("pdf_generated");
        when(service.completeDirectPdf(eq(7L), eq(CALC_JSON), any())).thenReturn(done);

        mvc.perform(withAuth(post(API + "/report-pdf-direct")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Financial planning PDF generated successfully"))
                .andExpect(jsonPath("$.data.report_id").value(7))
                .andExpect(jsonPath("$.data.pdf_status").value("pdf_generated"))
                .andExpect(jsonPath("$.data.report_pdf_url").value(org.hamcrest.Matchers.startsWith(
                        API + "/reports/" + KEY + "?expires=")));
    }

    @Test
    void directPdfFailuresMapToErrorCodes() throws Exception {
        when(service.renderPdf(PLANNING)).thenThrow(new PdfGenerationException("pdf generation: x", null));
        mvc.perform(withAuth(post(API + "/report-pdf-direct")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_REPORT_001"))
                .andExpect(jsonPath("$.message").value("Unable to generate the financial planning PDF."));
        verify(service).markDirectPdfFailed(7L, "pdf generation: x", CALC_JSON);

        org.mockito.Mockito.reset(service);
        setUp();
        when(service.renderPdf(PLANNING)).thenReturn(new byte[] {1});
        when(service.completeDirectPdf(anyLong(), any(), any())).thenThrow(new StorageException("upload", null));
        mvc.perform(withAuth(post(API + "/report-pdf-direct")).header("X-User-ID", "5").content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_STORAGE_001"))
                .andExpect(jsonPath("$.data.error").doesNotExist());

        org.mockito.Mockito.reset(service);
        when(service.createRequest(anyLong(), any(), any(), anyString())).thenThrow(new IllegalStateException("db"));
        mvc.perform(withAuth(post(API + "/report-pdf-direct")).header("X-User-ID", "5").content("{}"))
                .andExpect(jsonPath("$.code").value("FP_STORAGE_ERROR"));
    }

    // ---- /report ----

    @Test
    void syncReportReturnsTheSummary() throws Exception {
        FinancialPlannerReport done = report(KEY);
        done.setStatus("email_sent");
        when(service.generateReport(eq(REQUEST), any())).thenReturn(new ReportService.GeneratedReport(done, PLANNING,
                true, "Report email sent successfully to customer@example.com."));

        mvc.perform(withAuth(post(API + "/report")).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Financial planner report generated successfully"))
                .andExpect(jsonPath("$.data.status").value("email_sent"))
                .andExpect(jsonPath("$.data.score.value").value(PLANNING.data().score().value()))
                .andExpect(jsonPath("$.data.email_status.sent").value(true))
                .andExpect(jsonPath("$.data.pdf_status.saved").value(true))
                .andExpect(jsonPath("$.data.report_pdf_path").value(KEY))
                .andExpect(jsonPath("$.data.customer.full_name").isNotEmpty());
        verify(service).storeResponse(eq(done), any());
    }

    @Test
    void syncReportFailuresAreClassifiedWithoutLeakingInternals() throws Exception {
        when(service.generateReport(any(), any())).thenThrow(new MailDeliveryException("send report email: x", null));
        mvc.perform(withAuth(post(API + "/report")).content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_EMAIL_001"));

        doThrow(new IllegalStateException("row value 9000000000")).when(service).generateReport(any(), any());
        mvc.perform(withAuth(post(API + "/report")).content("{}"))
                .andExpect(jsonPath("$.code").value("FP_STORAGE_ERROR"))
                .andExpect(jsonPath("$.message").value(
                        "database store: financial planner report could not be stored"));
    }

    @Test
    void syncReportResponseStoreFailureIs500() throws Exception {
        when(service.generateReport(any(), any())).thenReturn(new ReportService.GeneratedReport(report(""),
                PLANNING, true, "sent"));
        doThrow(new IllegalStateException("db")).when(service).storeResponse(any(), any());

        mvc.perform(withAuth(post(API + "/report")).content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value(
                        "Financial planner report was generated, but the Tejas response could not be stored"));
    }

    // ---- /reports ----

    @Test
    void listMasksContactAndEmailAndSignsLinks() throws Exception {
        FinancialPlannerReport row = report(KEY);
        row.setContact("9876543210");
        row.setEmail("customer@example.com");
        row.setStatus("pdf_generated");
        when(service.listReports(5L)).thenReturn(List.of(row, report(null)));

        mvc.perform(withAuth(get(API + "/reports")).header("X-User-ID", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Financial planner reports fetched successfully"))
                .andExpect(jsonPath("$.count").value(2))
                .andExpect(jsonPath("$.data[0].contact").value("******3210"))
                .andExpect(jsonPath("$.data[0].email").value("cu***@example.com"))
                .andExpect(jsonPath("$.data[0].report_pdf_url").value(org.hamcrest.Matchers.containsString(
                        "&signature=")))
                .andExpect(jsonPath("$.data[1].report_pdf_url").value(""))
                .andExpect(jsonPath("$.data[1].score_value").value(0));
    }

    @Test
    void listFailureIs500() throws Exception {
        when(service.listReports(5L)).thenThrow(new IllegalStateException("db"));

        mvc.perform(withAuth(get(API + "/reports")).header("X-User-ID", "5"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_LIST_500"));
    }

    // ---- downloads ----

    @Test
    void signedDownloadServesThePdfWithoutAnApiKey() throws Exception {
        when(service.downloadPdf(KEY)).thenReturn(new byte[] {'%', 'P'});

        mvc.perform(get(signer.sign(API + "/reports/" + KEY)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Cache-Control", "private, no-store"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString(
                        "20261212_report-7_abc_Financial_Planning_Report.pdf")));
    }

    @Test
    void downloadErrors() throws Exception {
        mvc.perform(get(API + "/reports/" + KEY)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("REPORT_LINK_REQUIRED_401"));
        mvc.perform(get(signer.sign(API + "/reports/reports/a.txt"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("invalid report path"));
        when(service.downloadPdf(anyString())).thenThrow(new StorageException("download PDF from S3 failed", null));
        mvc.perform(get(signer.sign(API + "/reports/" + KEY))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FP_404"));
    }

    // ---- helpers ----

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"NULL,report_generated", "Completed,report_generated",
        "requested,report_processing", "ERROR,report_failed", "pdf_generated,pdf_generated"})
    void statusesNormalize(String status, String expected) {
        assertThat(ReportController.normalizeStatus(status)).isEqualTo(expected);
    }

    @Test
    void causeListsExceptionTypesOnly() {
        assertThat(ErrorClassifier.cause(new IllegalStateException("secret", new java.io.IOException("x"))))
                .isEqualTo("java.lang.IllegalStateException <- java.io.IOException");
        assertThat(ReportController.safeMessage(new PlanningException("score failed"))).isEqualTo("score failed");
    }

    private static MockHttpServletRequestBuilder withAuth(MockHttpServletRequestBuilder builder) {
        return builder.header("X-API-Key", TestSettings.API_KEY).contentType(MediaType.APPLICATION_JSON);
    }

    private static FinancialPlannerReport report(String key) {
        FinancialPlannerReport report = new FinancialPlannerReport();
        report.setId(7L);
        report.setUserId(5L);
        report.setFullName("Test Customer");
        report.setReportPdfPath(key);
        return report;
    }
}
