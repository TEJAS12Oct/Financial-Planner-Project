package com.tejas.financialplanner.service.report;

import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.util.ReportFiles;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.service.mail.ReportMailer;
import com.tejas.financialplanner.exception.PdfGenerationException;
import com.tejas.financialplanner.service.pdf.ReportPdfGenerator;
import com.tejas.financialplanner.entity.FinancialPlannerReport;
import com.tejas.financialplanner.entity.FinancialPlannerSelectedGoal;
import com.tejas.financialplanner.repository.ReportRepository;
import com.tejas.financialplanner.repository.SelectedGoalRepository;
import com.tejas.financialplanner.service.planning.TestRequests;
import com.tejas.financialplanner.service.planning.PlanningEngine;
import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.service.storage.ReportStorage;
import com.tejas.financialplanner.exception.StorageException;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Report lifecycle against an in-memory repository and mocked PDF, S3 and SMTP. Synthetic data only. */
class ReportServiceTest {

    private static final byte[] PDF = "%PDF-test".getBytes(StandardCharsets.US_ASCII);
    private static final String KEY = "reports/20261212_120000_report-7_abc_Financial_Planning_Report.pdf";

    private final Map<Long, FinancialPlannerReport> rows = new HashMap<>();
    private final ReportRepository reports = mock(ReportRepository.class);
    private final SelectedGoalRepository goals = mock(SelectedGoalRepository.class);
    private final ReportPdfGenerator pdfGenerator = mock(ReportPdfGenerator.class);
    private final ReportStorage storage = mock(ReportStorage.class);
    private final ReportMailer mailer = mock(ReportMailer.class);
    private final FinancialPlannerRequest request = ReportFixtures.marriedRequest();
    private ReportService service;

    @BeforeEach
    void setUp() {
        when(reports.save(any())).thenAnswer(inv -> {
            FinancialPlannerReport row = inv.getArgument(0);
            if (row.getId() == null) {
                row.setId(7L);
            }
            rows.put(row.getId(), row);
            return row;
        });
        when(reports.findById(anyLong())).thenAnswer(inv -> Optional.ofNullable(rows.get(inv.<Long>getArgument(0))));
        when(storage.upload(anyString(), any())).thenReturn(new ReportStorage.StoredReport(
                "https://test-bucket.s3.ap-south-1.amazonaws.com/" + KEY, KEY));
        when(storage.folder()).thenReturn("reports");
        when(pdfGenerator.generate(any())).thenReturn(PDF);
        service = service(false, new PlanningEngine(TestRequests.CLOCK));
    }

    // ---- create ----

    @Test
    void createStoresTheRequestBeforePlanning() throws Exception {
        FinancialPlannerReport row = service.createRequest(42, request, ReportFixtures.marriedBody(), "report_json");

        assertThat(row.getId()).isEqualTo(7L);
        assertThat(row.getUserId()).isEqualTo(42L);
        assertThat(row.getStatus()).isEqualTo("calculation_in_progress");
        assertThat(row.getRequestType()).isEqualTo("report_json");
        assertThat(row.getPdfStatus()).isEqualTo("not_started");
        assertThat(row.getStorageStatus()).isEqualTo("request_saved");
        assertThat(row.getCalculationEngine()).isEqualTo("tejas-planning-engine");
        assertThat(row.getCalculationEngineVersion()).isEqualTo(PlanningEngine.CALCULATION_ENGINE_VERSION);
        assertThat(row.getRequestPayload()).isEqualTo(new String(ReportFixtures.marriedBody(), StandardCharsets.UTF_8));
        assertThat(row.getCalculationPayload()).isEqualTo("{}");
        assertThat(row.getFullName()).isNotBlank();
        assertThat(json(row.getDatabaseStatus()).get("id").asLong()).isEqualTo(7L);
        assertThat(json(row.getEmailStatus()).get("message").asText()).isEqualTo("Report email not attempted");
        JsonNode goal = json(row.getSelectedGoalsJson()).get(0);
        assertThat(goal.has("key")).isTrue();
        assertThat(goal.has("customName")).isEqualTo(!request.selectedGoals().get(0).customName().isEmpty());
    }

    @Test
    void syncReportRowsStartAsRequested() {
        FinancialPlannerReport row = service.createRequest(0, request, ReportFixtures.marriedBody(), "report");
        assertThat(row.getStatus()).isEqualTo("report_requested");
    }

    @Test
    void createRejectsARequestWithoutGoals() {
        FinancialPlannerRequest noGoals = ReportFixtures.marriedRequest();
        noGoals.setSelectedGoals(List.of());

        assertThatThrownBy(() -> service.createRequest(1, noGoals, new byte[0], "report_json"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(reports, never()).save(any());
    }

    // ---- calculate / complete / fail ----

    @Test
    void calculationErrorsArePrefixed() throws Exception {
        PlanningEngine failing = mock(PlanningEngine.class);
        when(failing.calculate(any())).thenThrow(new PlanningException("score engine failed"));

        assertThatThrownBy(() -> service(false, failing).calculate(request)).isInstanceOf(PlanningException.class)
                .hasMessage("calculate Tejas financial plan: score engine failed");
    }

    @Test
    void completeStructuredStoresResultAndGoalRows() throws Exception {
        long id = service.createRequest(1, request, ReportFixtures.marriedBody(), "report_json").getId();
        ReportService.Calculation calc = service.calculate(request);
        byte[] response = ReportFixtures.structuredJson(calc.planning());

        FinancialPlannerReport row = service.completeStructured(id, request, calc.planning(), calc.json(), response);

        assertThat(row.getStatus()).isEqualTo("structured_json_generated");
        assertThat(row.getStorageStatus()).isEqualTo("structured_response_saved");
        assertThat(row.getCalculationStatusCode()).isEqualTo(200);
        assertThat(row.getScoreValue()).isEqualTo((long) calc.planning().data().score().value());
        assertThat(row.getResponsePayload()).isEqualTo(new String(response, StandardCharsets.UTF_8));
        assertThat(row.getGeneratedAt()).isNotNull();
        assertThat(json(row.getEmailStatus()).has("error")).isTrue();
        assertThat(json(row.getDatabaseStatus()).get("saved").asBoolean()).isTrue();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<FinancialPlannerSelectedGoal>> saved = ArgumentCaptor.forClass(List.class);
        verify(goals).saveAll(saved.capture());
        assertThat(saved.getValue()).hasSize(request.selectedGoals().size())
                .allSatisfy(goal -> assertThat(goal.getReportId()).isEqualTo(id));
    }

    @Test
    void goalRowFailureIsRecordedOnTheReport() throws Exception {
        long id = service.createRequest(1, request, ReportFixtures.marriedBody(), "report_json").getId();
        ReportService.Calculation calc = service.calculate(request);
        when(goals.saveAll(any())).thenThrow(new IllegalStateException("db down"));

        assertThatThrownBy(() -> service.completeStructured(id, request, calc.planning(), calc.json(), "{}".getBytes()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("selected goals");
        assertThat(rows.get(id).getStatus()).isEqualTo("goal_save_failed");
    }

    @Test
    void markFailedStoresTheClassifiedError() throws Exception {
        long id = service.createRequest(1, request, ReportFixtures.marriedBody(), "report_json").getId();

        service.markFailed(id, "calculation_failed", "calculate Tejas financial plan: score engine failed",
                "{\"x\":1}".getBytes());

        FinancialPlannerReport row = rows.get(id);
        assertThat(row.getStatus()).isEqualTo("calculation_failed");
        assertThat(row.getCalculationErrorCode()).isEqualTo(ErrorClassifier.CALCULATION);
        assertThat(row.getFailedModule()).isEqualTo("score_engine");
        assertThat(row.getStorageStatus()).isEqualTo("calculation_failure_saved");
        JsonNode payload = json(row.getCalculationPayload());
        assertThat(payload.get("operation").asText()).isEqualTo("report_json");
        assertThat(payload.get("raw_response").asText()).isEqualTo("{\"x\":1}");
        assertThat(json(row.getEmailStatus()).get("message").asText()).contains("because report generation failed");

        service.markFailed(id, " ", "x", null);
        assertThat(rows.get(id).getStatus()).isEqualTo("planning_service_error");
        assertThat(json(rows.get(id).getCalculationPayload()).has("raw_response")).isFalse();
    }

    @Test
    void missingReportsAreReported() {
        assertThatThrownBy(() -> service.processPdf(99)).isInstanceOf(IllegalStateException.class)
                .hasMessage("report 99 not found in database store");
    }

    // ---- background PDF ----

    @Test
    void backgroundPdfIsUploadedAndEmailSkippedByDefault() {
        long id = storedReport();

        service.processPdf(id);

        FinancialPlannerReport row = rows.get(id);
        assertThat(row.getStatus()).isEqualTo("pdf_generated");
        assertThat(row.getStorageStatus()).isEqualTo("s3_uploaded");
        assertThat(row.getReportPdfPath()).isEqualTo(KEY);
        assertThat(json(row.getEmailStatus()).get("message").asText()).isEqualTo("Email sending skipped");
        ArgumentCaptor<String> name = ArgumentCaptor.forClass(String.class);
        verify(storage).upload(name.capture(), eq(PDF));
        assertThat(name.getValue()).matches("\\d{8}_\\d{6}_report-7_[0-9a-f]{12}_Financial_Planning_Report\\.pdf");
        verify(mailer, never()).sendReport(any(), any(), any(), any());
    }

    @Test
    void backgroundEmailIsSentWhenEnabled() {
        service = service(true, new PlanningEngine(TestRequests.CLOCK));
        long id = storedReport();

        service.processPdf(id);

        verify(mailer).sendReport(rows.get(id).getEmail(), rows.get(id).getFullName(),
                ReportFiles.ATTACHMENT_NAME, PDF);
        assertThat(rows.get(id).getStatus()).isEqualTo("email_sent");
        assertThat(json(rows.get(id).getEmailStatus()).get("sent").asBoolean()).isTrue();
    }

    @Test
    void backgroundEmailFailureIsRecorded() {
        service = service(true, new PlanningEngine(TestRequests.CLOCK));
        long id = storedReport();
        doThrow(new MailDeliveryException("send SMTP message: rejected", null)).when(mailer)
                .sendReport(any(), any(), any(), any());

        assertThatThrownBy(() -> service.processPdf(id)).isInstanceOf(MailDeliveryException.class);
        assertThat(rows.get(id).getStatus()).isEqualTo("email_failed");
        assertThat(rows.get(id).getFailedModule()).isEqualTo("email_delivery");
    }

    @Test
    void backgroundPdfFailuresAreRecordedPerStage() {
        long id = storedReport();
        when(pdfGenerator.generate(any())).thenThrow(new PdfGenerationException("pdf generation: broken", null));
        assertThatThrownBy(() -> service.processPdf(id)).isInstanceOf(PdfGenerationException.class);
        assertThat(rows.get(id).getStatus()).isEqualTo("pdf_generation_failed");
        assertThat(rows.get(id).getCalculationErrorCode()).isEqualTo(ErrorClassifier.PDF);

        org.mockito.Mockito.doReturn(PDF).when(pdfGenerator).generate(any());
        when(storage.upload(anyString(), any())).thenThrow(new StorageException("upload PDF to S3 failed", null));
        assertThatThrownBy(() -> service.processPdf(id)).isInstanceOf(StorageException.class);
        assertThat(rows.get(id).getStatus()).isEqualTo("pdf_upload_failed");
        assertThat(rows.get(id).getFailedModule()).isEqualTo("s3_storage");
        assertThat(rows.get(id).getCalculationErrorCode()).isEqualTo(ErrorClassifier.S3);

        service.markPdfNotQueued(id);
        assertThat(rows.get(id).getStatus()).isEqualTo("pdf_generation_failed");
        assertThat(rows.get(id).getErrorMessage()).contains("queue is full");
    }

    // ---- direct PDF ----

    @Test
    void directPdfIsUploadedAndStored() throws Exception {
        long id = service.createRequest(1, request, ReportFixtures.marriedBody(), "report_pdf_direct").getId();
        ReportService.Calculation calc = service.calculate(request);

        assertThat(service.renderPdf(calc.planning())).isEqualTo(PDF);
        FinancialPlannerReport row = service.completeDirectPdf(id, calc.json(), PDF);

        assertThat(row.getStatus()).isEqualTo("pdf_generated");
        assertThat(row.getReportPdfPath()).isEqualTo(KEY);
        assertThat(json(row.getDatabaseStatus()).get("report_pdf_path").asText()).isEqualTo(KEY);
    }

    @Test
    void directPdfFailuresAreRecorded() throws Exception {
        long id = service.createRequest(1, request, ReportFixtures.marriedBody(), "report_pdf_direct").getId();
        when(storage.upload(anyString(), any())).thenThrow(new StorageException("upload PDF to S3 failed", null));

        assertThatThrownBy(() -> service.completeDirectPdf(id, "{}".getBytes(), PDF))
                .isInstanceOf(StorageException.class);
        assertThat(rows.get(id).getStorageStatus()).isEqualTo("s3_upload_failed");

        service.markDirectPdfFailed(id, "", "{\"a\":1}".getBytes());
        assertThat(rows.get(id).getStatus()).isEqualTo("pdf_generation_failed");
        assertThat(rows.get(id).getErrorMessage()).isEqualTo("Failed to generate financial planning PDF");
        assertThat(rows.get(id).getCalculationPayload()).isEqualTo("{\"a\":1}");
        service.markDirectPdfFailed(id, "pdf generation: x", null);
        assertThat(rows.get(id).getErrorMessage()).isEqualTo("pdf generation: x");
    }

    // ---- synchronous report ----

    @Test
    void syncReportCalculatesUploadsEmailsAndSavesGoals() throws Exception {
        ReportService.GeneratedReport generated = service.generateReport(request, ReportFixtures.marriedBody());

        assertThat(generated.emailSent()).isTrue();
        assertThat(generated.report().getStatus()).isEqualTo("email_sent");
        assertThat(generated.report().getUserId()).isZero();
        verify(mailer).sendReport(any(), any(), eq(ReportFiles.ATTACHMENT_NAME), eq(PDF));
        verify(goals).saveAll(any());

        service.storeResponse(generated.report(), Map.of("success", true));
        assertThat(rows.get(generated.report().getId()).getResponsePayload()).isEqualTo("{\"success\":true}");
    }

    @Test
    void syncReportRecordsEachFailure() throws Exception {
        PlanningEngine failing = mock(PlanningEngine.class);
        when(failing.calculate(any())).thenThrow(new PlanningException("boom"));
        assertThatThrownBy(() -> service(false, failing).generateReport(request, new byte[0]))
                .isInstanceOf(PlanningException.class);
        assertThat(rows.get(7L).getStatus()).isEqualTo("report_failed");

        when(storage.upload(anyString(), any())).thenThrow(new StorageException("upload PDF to S3 failed", null));
        assertThatThrownBy(() -> service.generateReport(request, new byte[0])).isInstanceOf(StorageException.class);
        assertThat(rows.get(7L).getStatus()).isEqualTo("pdf_upload_failed");
    }

    @Test
    void syncReportEmailFailureIsRecordedAndWrapped() {
        doThrow(new MailDeliveryException("send SMTP message: rejected", null)).when(mailer)
                .sendReport(any(), any(), any(), any());

        assertThatThrownBy(() -> service.generateReport(request, new byte[0]))
                .isInstanceOf(MailDeliveryException.class).hasMessageStartingWith("send report email:");
        assertThat(rows.get(7L).getStatus()).isEqualTo("email_failed");
        verify(goals, never()).saveAll(any());
    }

    // ---- reads ----

    @Test
    void downloadChecksTheKeyBeforeReadingS3() {
        when(storage.download(KEY)).thenReturn(PDF);
        assertThat(service.downloadPdf("/" + KEY)).isEqualTo(PDF);

        assertThatThrownBy(() -> service.downloadPdf("other/a.pdf")).isInstanceOf(StorageException.class)
                .hasMessage("invalid report folder");
        when(storage.download("reports/empty.pdf")).thenReturn(new byte[0]);
        assertThatThrownBy(() -> service.downloadPdf("reports/empty.pdf")).hasMessage("empty PDF received from S3");
    }

    @Test
    void listDelegatesToTheRepository() {
        when(reports.findByUserIdOrderByCreatedAtDesc(5L)).thenReturn(List.of(new FinancialPlannerReport()));
        assertThat(service.listReports(5)).hasSize(1);
    }

    @Test
    void staticHelpersWork() {
        assertThat(ReportService.storedEmailStatus(null)).containsEntry("sent", false)
                .containsEntry("message", "Report email was not sent by the structured JSON endpoint")
                .containsEntry("error", "");
        assertThat(ReportService.storedEmailStatus(Map.of("sent", "yes"))).containsEntry("message",
                "Report email sent successfully");
        assertThat(ReportService.storedEmailStatus(Map.of("message", "kept"))).containsEntry("message", "kept");
        assertThat(ReportService.parseInstant("2026-01-15T10:00:00+05:30")).hasToString("2026-01-15T04:30:00Z");
        assertThat(ReportService.parseInstant(" ")).isNull();
        assertThat(ReportService.parseInstant(null)).isNull();
        assertThat(ReportService.parseInstant("bad")).isNull();
    }

    // ---- helpers ----

    private long storedReport() {
        try {
            long id = service.createRequest(1, request, ReportFixtures.marriedBody(), "report_json").getId();
            ReportService.Calculation calc = service.calculate(request);
            service.completeStructured(id, request, calc.planning(), calc.json(),
                    ReportFixtures.structuredJson(calc.planning()));
            return id;
        } catch (PlanningException e) {
            throw new IllegalStateException(e);
        }
    }

    private ReportService service(boolean emailEnabled, PlanningEngine engine) {
        TejasProperties props = TestSettings.properties(TestSettings.security(true, List.of()),
                new TejasProperties.RateLimit(true, 60, 2), List.of(), TestSettings.mail(emailEnabled), "reports");
        return new ReportService(reports, goals, engine, pdfGenerator, storage, mailer, ReportFixtures.MAPPER,
                TestRequests.CLOCK, props);
    }

    private static JsonNode json(String text) {
        try {
            return ReportFixtures.MAPPER.readTree(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
