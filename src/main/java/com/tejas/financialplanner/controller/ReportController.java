package com.tejas.financialplanner.controller;

import com.tejas.financialplanner.dto.response.ApiResponse;
import com.tejas.financialplanner.util.Masking;
import com.tejas.financialplanner.util.UserIds;
import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.exception.PdfGenerationException;
import com.tejas.financialplanner.entity.FinancialPlannerReport;
import com.tejas.financialplanner.service.planning.FinancialScore;
import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.util.ReportPaths;
import com.tejas.financialplanner.service.report.ReportPdfJob;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.service.report.ReportService;
import com.tejas.financialplanner.mapper.StructuredReportMapper;
import com.tejas.financialplanner.security.ReportSigner;
import com.tejas.financialplanner.exception.StorageException;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

/** Report endpoints. Logs carry report ids, never personal data. */
@RestController
@RequestMapping("/api/tejas-financial-planner")
@Tag(name = "Reports", description = "Generate, list and download financial planning reports.")
public class ReportController {

    static final String VALIDATION = "VAL_001";
    static final String STORE_FAILED = "Unable to store the financial planner request";
    private static final String REPORT_ID = "report_id";
    private static final String MESSAGE = "message";
    private static final Logger LOG = LoggerFactory.getLogger(ReportController.class);

    private final ReportRequests requests;
    private final ReportService service;
    private final ReportPdfJob pdfJob;
    private final ReportSigner signer;
    private final ObjectMapper mapper;

    public ReportController(ReportRequests requests, ReportService service, ReportPdfJob pdfJob,
                            ReportSigner signer, ObjectMapper mapper) {
        this.requests = requests;
        this.service = service;
        this.pdfJob = pdfJob;
        this.signer = signer;
        this.mapper = mapper;
    }

    @Operation(operationId = "post_financial_planner_report_json",
            summary = "Generate the structured financial plan JSON; the PDF is produced in the background")
    @PostMapping(value = "/report-json", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> reportJson(@RequestHeader(value = UserIds.HEADER, required = false) String userHeader,
                                        @RequestBody(required = false) byte[] body) {
        long userId = UserIds.parse(userHeader);
        FinancialPlannerRequest request = requests.read(body);
        LOG.info("generating structured financial planner report, goals={}", request.selectedGoals().size());
        FinancialPlannerReport pending = create(userId, request, body, "report_json");
        if (pending == null) {
            return storeFailed();
        }
        long reportId = pending.getId();
        ReportService.Calculation calculation;
        try {
            calculation = service.calculate(request);
        } catch (PlanningException e) {
            return calculationFailed(reportId, e.getMessage());
        }
        byte[] responseBytes;
        try {
            responseBytes = mapper.writeValueAsBytes(StructuredReportMapper.toStructured(calculation.planning()));
        } catch (JsonProcessingException e) {
            service.markFailed(reportId, "response_serialization_failed", "serialize response: "
                    + e.getOriginalMessage(), calculation.json());
            return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.RESPONSE,
                    "Structured report was generated but could not be serialized"));
        }
        try {
            service.completeStructured(reportId, request, calculation.planning(), calculation.json(), responseBytes);
        } catch (RuntimeException e) {
            LOG.error("failed to store structured financial planner report, report_id={}, cause={}", reportId, ErrorClassifier.cause(e));
            return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.STORAGE,
                    "Structured report was generated but could not be stored"));
        }
        LOG.info("structured financial planner report stored, report_id={}, response_bytes={}", reportId,
                responseBytes.length);
        startPdfJob(reportId);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(responseBytes);
    }

    @Operation(operationId = "post_financial_planner_report_pdf_direct",
            summary = "Generate the financial planning PDF and upload it to S3")
    @PostMapping(value = "/report-pdf-direct", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> reportPdfDirect(
            @RequestHeader(value = UserIds.HEADER, required = false) String userHeader,
            @RequestBody(required = false) byte[] body) {
        long userId = UserIds.parse(userHeader);
        FinancialPlannerRequest request = requests.read(body);
        FinancialPlannerReport pending = create(userId, request, body, "report_pdf_direct");
        if (pending == null) {
            return storeFailed();
        }
        long reportId = pending.getId();
        ReportService.Calculation calculation;
        try {
            calculation = service.calculate(request);
        } catch (PlanningException e) {
            return calculationFailed(reportId, e.getMessage());
        }
        byte[] pdf;
        try {
            pdf = service.renderPdf(calculation.planning());
        } catch (RuntimeException e) {
            LOG.error("direct PDF generation failed, report_id={}, cause={}", reportId, ErrorClassifier.cause(e));
            service.markDirectPdfFailed(reportId, e.getMessage(), calculation.json());
            return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.PDF,
                    "Unable to generate the financial planning PDF.", Map.of(REPORT_ID, reportId)));
        }
        FinancialPlannerReport completed;
        try {
            completed = service.completeDirectPdf(reportId, calculation.json(), pdf);
        } catch (RuntimeException e) {
            LOG.error("failed to upload or finalize direct PDF report, report_id={}, cause={}", reportId, ErrorClassifier.cause(e));
            return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.S3,
                    "PDF was generated but could not be uploaded to S3 or saved successfully.",
                    Map.of(REPORT_ID, reportId)));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put(REPORT_ID, completed.getId());
        data.put("full_name", completed.getFullName());
        data.put("email", completed.getEmail());
        data.put("pdf_status", completed.getPdfStatus());
        data.put("report_pdf_url", downloadLink(completed));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put(MESSAGE, "Financial planning PDF generated successfully");
        response.put("data", data);
        return ResponseEntity.ok(response);
    }

    @Operation(operationId = "post_financial_planner_report",
            summary = "Generate the report, upload the PDF and email it to the customer")
    @PostMapping(value = "/report", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> report(@RequestBody(required = false) byte[] body) {
        FinancialPlannerRequest request = requests.read(body);
        ReportService.GeneratedReport generated;
        try {
            generated = service.generateReport(request, body);
        } catch (PlanningException | RuntimeException e) {
            String message = safeMessage(e);
            LOG.error("failed to generate financial planner report: {}, cause={}", message, ErrorClassifier.cause(e));
            ErrorClassifier.Detail detail = ErrorClassifier.classify(message);
            return ResponseEntity.status(detail.httpStatus()).body(ApiResponse.error(detail.code(),
                    detail.message()));
        }
        Map<String, Object> response = generateReportResponse(request, generated);
        try {
            service.storeResponse(generated.report(), response);
        } catch (RuntimeException e) {
            LOG.error("failed to store Tejas report response, report_id={}, cause={}", generated.report().getId(), ErrorClassifier.cause(e));
            return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.STORAGE,
                    "Financial planner report was generated, but the Tejas response could not be stored"));
        }
        return ResponseEntity.ok(response);
    }

    @Operation(operationId = "list_financial_planner_reports",
            summary = "List the caller's stored reports; contact and email are masked")
    @GetMapping(value = "/reports", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> listReports(
            @RequestHeader(value = UserIds.HEADER, required = false) String userHeader) {
        long userId = UserIds.parse(userHeader);
        List<FinancialPlannerReport> reports;
        try {
            reports = service.listReports(userId);
        } catch (RuntimeException e) {
            LOG.error("failed to list financial planner reports, cause={}", ErrorClassifier.cause(e));
            return ResponseEntity.internalServerError().body(ApiResponse.error("FP_LIST_500",
                    "Unable to fetch financial planner reports"));
        }
        List<ReportListItem> items = reports.stream().map(this::listItem).toList();
        return ResponseEntity.ok(new ReportList(true, "Financial planner reports fetched successfully",
                items.size(), items));
    }

    @Operation(operationId = "get_financial_planner_report_pdf",
            summary = "Download a generated report PDF through a signed link")
    @GetMapping("/reports/**")
    public ResponseEntity<?> downloadReport(HttpServletRequest http) {
        String prefix = ReportPaths.DOWNLOAD_PREFIX;
        String uri = http.getRequestURI();
        String encoded = uri.startsWith(prefix) ? uri.substring(prefix.length()) : "";
        String reference = UriUtils.decode(encoded, StandardCharsets.UTF_8).trim();
        if (reference.isEmpty() || !reference.toLowerCase(Locale.ROOT).endsWith(".pdf")) {
            return ResponseEntity.badRequest().body(ApiResponse.error(VALIDATION, "invalid report path"));
        }
        byte[] pdf;
        try {
            pdf = service.downloadPdf(reference);
        } catch (StorageException e) {
            LOG.warn("report PDF download failed: {}", e.getMessage());
            return ResponseEntity.status(404).body(ApiResponse.error("FP_404",
                    "generated PDF report not found in S3"));
        }
        String filename = reference.substring(reference.lastIndexOf('/') + 1);
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename).build().toString())
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    // ---- helpers ----

    private FinancialPlannerReport create(long userId, FinancialPlannerRequest request, byte[] body, String type) {
        try {
            return service.createRequest(userId, request, body, type);
        } catch (RuntimeException e) {
            LOG.error("failed to store financial planner request before planning, cause={}", ErrorClassifier.cause(e));
            return null;
        }
    }

    private static ResponseEntity<ApiResponse> storeFailed() {
        return ResponseEntity.internalServerError().body(ApiResponse.error(ErrorClassifier.STORAGE, STORE_FAILED));
    }

    private ResponseEntity<ApiResponse> calculationFailed(long reportId, String message) {
        String status = message.toLowerCase(Locale.ROOT).contains("pdf generation")
                ? "pdf_generation_failed" : "calculation_failed";
        try {
            service.markFailed(reportId, status, message, null);
        } catch (RuntimeException e) {
            LOG.error("failed to persist planning failure, report_id={}, cause={}", reportId, ErrorClassifier.cause(e));
        }
        LOG.error("planning engine request failed, report_id={}", reportId);
        ErrorClassifier.Detail detail = ErrorClassifier.classify(message);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put(REPORT_ID, reportId);
        data.put("failed_module", detail.module());
        return ResponseEntity.status(detail.httpStatus())
                .body(ApiResponse.error(detail.code(), detail.message(), data));
    }

    private void startPdfJob(long reportId) {
        try {
            pdfJob.run(reportId);
        } catch (TaskRejectedException e) {
            LOG.error("background PDF job could not be queued, report_id={}", reportId);
            service.markPdfNotQueued(reportId);
        }
    }

    private String downloadLink(FinancialPlannerReport report) {
        String reference = firstNonBlank(report.getReportPdfPath(), report.getReportPdfUrl());
        String path = ReportPaths.downloadPath(reference);
        return path.isEmpty() ? "" : signer.sign(path);
    }

    private ReportListItem listItem(FinancialPlannerReport report) {
        return new ReportListItem(report.getId(), report.getUserId(), report.getFullName(),
                Masking.phone(report.getContact()), Masking.email(report.getEmail()), report.getStatus(),
                report.getScoreValue() == null ? 0 : report.getScoreValue(), nullToEmpty(report.getScoreLabel()),
                downloadLink(report), report.getCreatedAt());
    }

    private Map<String, Object> generateReportResponse(FinancialPlannerRequest request,
                                                       ReportService.GeneratedReport generated) {
        PlanningResponse.Data planning = generated.planning().data();
        FinancialPlannerReport report = generated.report();
        Map<String, Object> customerData = planning.customer() == null ? Map.of() : planning.customer();
        Map<String, Object> customer = new LinkedHashMap<>();
        customer.put("full_name", firstNonBlank(text(customerData.get("full_name")),
                request.get(RequestField.FULL_NAME)));
        customer.put("email", firstNonBlank(text(customerData.get("email")), request.get(RequestField.EMAIL)));
        customer.put("age", customerData.get("age") instanceof Number n ? n.intValue() : 0);
        String link = downloadLink(report);
        String path = nullToEmpty(report.getReportPdfPath()).trim();

        Map<String, Object> data = new LinkedHashMap<>();
        data.put(REPORT_ID, report.getId());
        data.put("status", normalizeStatus(report.getStatus()));
        data.put("customer", customer);
        data.put("score", Map.of("value", planning.score().value(),
                "label", FinancialScore.label(planning.score().value())));
        data.put("report_pdf_url", link);
        data.put("report_pdf_path", path);
        data.put("email_status", Map.of("sent", generated.emailSent(), MESSAGE, generated.emailMessage()));
        Map<String, Object> pdfStatus = new LinkedHashMap<>();
        pdfStatus.put("saved", !link.isEmpty());
        pdfStatus.put("report_pdf_url", link);
        pdfStatus.put("report_pdf_path", path);
        data.put("pdf_status", pdfStatus);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("success", true);
        response.put(MESSAGE, "Financial planner report generated successfully");
        response.put("data", data);
        return response;
    }

    /** Maps a stored status to one of the statuses the API reports. */
    static String normalizeStatus(String status) {
        String value = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "", "completed", "success", "successful", "generated", "report_completed" -> "report_generated";
            case "processing", "requested", "report_requested" -> "report_processing";
            case "failed", "error", "report_failed" -> "report_failed";
            default -> value;
        };
    }

    /**
     * Messages written by this service are safe to return; anything else (for
     * example a database error that may quote stored values) is replaced.
     */
    static String safeMessage(Exception e) {
        boolean own = e instanceof PlanningException || e instanceof MailDeliveryException
                || e instanceof StorageException || e instanceof PdfGenerationException;
        return own ? e.getMessage() : "database store: financial planner report could not be stored";
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static String firstNonBlank(String first, String second) {
        String a = first == null ? "" : first.trim();
        return a.isEmpty() ? (second == null ? "" : second.trim()) : a;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    @JsonPropertyOrder({"report_id", "user_id", "full_name", "contact", "email", "status", "score_value",
        "score_label", "report_pdf_url", "created_at"})
    public record ReportListItem(
            @com.fasterxml.jackson.annotation.JsonProperty("report_id") long reportId,
            @com.fasterxml.jackson.annotation.JsonProperty("user_id") long userId,
            @com.fasterxml.jackson.annotation.JsonProperty("full_name") String fullName,
            String contact,
            String email,
            String status,
            @com.fasterxml.jackson.annotation.JsonProperty("score_value") long scoreValue,
            @com.fasterxml.jackson.annotation.JsonProperty("score_label") String scoreLabel,
            @com.fasterxml.jackson.annotation.JsonProperty("report_pdf_url") String reportPdfUrl,
            @com.fasterxml.jackson.annotation.JsonProperty("created_at") Instant createdAt) {
    }

    @JsonPropertyOrder({"success", "message", "count", "data"})
    public record ReportList(boolean success, String message, int count, List<ReportListItem> data) {
    }
}
