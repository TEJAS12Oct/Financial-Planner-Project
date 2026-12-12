package com.tejas.financialplanner.service.report;

import com.tejas.financialplanner.mapper.ReportRecords;
import com.tejas.financialplanner.mapper.SelectedGoalRows;
import com.tejas.financialplanner.mapper.StructuredReportMapper;
import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.util.ReportFiles;
import com.tejas.financialplanner.util.ReportPaths;
import com.tejas.financialplanner.config.TejasProperties;
import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.service.mail.ReportMailer;
import com.tejas.financialplanner.exception.PdfGenerationException;
import com.tejas.financialplanner.service.pdf.ReportPdfGenerator;
import com.tejas.financialplanner.entity.FinancialPlannerReport;
import com.tejas.financialplanner.entity.FinancialPlannerSelectedGoal;
import com.tejas.financialplanner.repository.ReportRepository;
import com.tejas.financialplanner.repository.SelectedGoalRepository;
import com.tejas.financialplanner.service.planning.FinancialScore;
import com.tejas.financialplanner.service.planning.PlanningEngine;
import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.service.storage.ReportStorage;
import com.tejas.financialplanner.exception.StorageException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Report lifecycle: the request is saved
 * before the calculation so every outcome is auditable, then the row is
 * completed or marked failed, and the PDF is generated, stored and emailed.
 */
@Service
public class ReportService {

    static final String ENGINE = "tejas-planning-engine";
    static final String REQUEST_TYPE_JSON = "report_json";
    static final String REQUEST_TYPE_PDF_DIRECT = "report_pdf_direct";
    static final String REQUEST_TYPE_REPORT = "report";
    private static final String PDF_GENERATED = "pdf_generated";
    private static final String MESSAGE = "message";
    private static final String SAVED = "saved";
    private static final Logger LOG = LoggerFactory.getLogger(ReportService.class);

    private final ReportRepository reports;
    private final SelectedGoalRepository goals;
    private final PlanningEngine engine;
    private final ReportPdfGenerator pdfGenerator;
    private final ReportStorage storage;
    private final ReportMailer mailer;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final boolean backgroundEmailEnabled;

    public ReportService(ReportRepository reports, SelectedGoalRepository goals, PlanningEngine engine,
                         ReportPdfGenerator pdfGenerator, ReportStorage storage, ReportMailer mailer,
                         ObjectMapper mapper, Clock clock, TejasProperties properties) {
        this.reports = reports;
        this.goals = goals;
        this.engine = engine;
        this.pdfGenerator = pdfGenerator;
        this.storage = storage;
        this.mailer = mailer;
        this.mapper = mapper;
        this.clock = clock;
        this.backgroundEmailEnabled = properties.mail().reportEmailEnabled();
    }

    /** Engine result plus its JSON, which is stored as the calculation payload. */
    public record Calculation(PlanningResponse planning, byte[] json) {
    }

    /** Result of the synchronous {@code /report} flow. */
    public record GeneratedReport(FinancialPlannerReport report, PlanningResponse planning, boolean emailSent,
                                  String emailMessage) {
    }

    // ---- request row ----

    public FinancialPlannerReport createRequest(long userId, FinancialPlannerRequest request, byte[] rawRequest,
                                                String requestType) {
        if (request.selectedGoals().isEmpty()) {
            throw new IllegalArgumentException("at least one selected goal is required");
        }
        FinancialPlannerReport report = ReportRecords.fromRequest(userId, request);
        report.setStatus(REQUEST_TYPE_REPORT.equals(requestType) ? "report_requested" : "calculation_in_progress");
        report.setRequestType(requestType);
        report.setCalculationEngine(ENGINE);
        report.setCalculationErrorCode("");
        report.setCalculationErrorMessage("");
        report.setFailedModule("");
        report.setCalculationEngineVersion(PlanningEngine.CALCULATION_ENGINE_VERSION);
        report.setAssumptionVersion(PlanningEngine.ASSUMPTION_VERSION);
        report.setResponseSchemaVersion(PlanningEngine.RESPONSE_SCHEMA_VERSION);
        report.setPdfStatus("not_started");
        report.setStorageStatus("request_saved");
        report.setSelectedGoalsJson(json(ReportRecords.goalsJson(request.selectedGoals())));
        report.setChildrenJson(json(request.children()));
        report.setRequestPayload(new String(rawRequest, java.nio.charset.StandardCharsets.UTF_8));
        report.setCalculationPayload("{}");
        report.setResponsePayload("{}");
        report.setEmailStatus(json(emailStatus(false, "Report email not attempted", "")));
        report.setDatabaseStatus(json(Map.of(SAVED, true, MESSAGE, "Report request stored before planning processing")));
        report.setErrorMessage("");
        FinancialPlannerReport saved = reports.save(report);
        saved.setDatabaseStatus(json(databaseStatus(saved, "Report request stored before planning processing")));
        return reports.save(saved);
    }

    public Calculation calculate(FinancialPlannerRequest request) throws PlanningException {
        PlanningResponse planning;
        try {
            planning = engine.calculate(request);
        } catch (PlanningException e) {
            throw new PlanningException("calculate Tejas financial plan: " + e.getMessage());
        }
        return new Calculation(planning, bytes(planning));
    }

    // ---- /report-json ----

    public FinancialPlannerReport completeStructured(long reportId, FinancialPlannerRequest request,
                                                     PlanningResponse planning, byte[] calculationJson,
                                                     byte[] responseJson) {
        FinancialPlannerReport report = load(reportId);
        applyPlanning(report, planning);
        report.setStatus("structured_json_generated");
        report.setStorageStatus("structured_response_saved");
        report.setCalculationStatusCode(200);
        report.setCalculationErrorCode("");
        report.setCalculationErrorMessage("");
        report.setFailedModule("");
        report.setCalculationPayload(text(calculationJson));
        report.setResponsePayload(text(responseJson));
        report.setEmailStatus(json(storedEmailStatus(planning.data().emailStatus())));
        Map<String, Object> dbStatus = databaseStatus(report, planning.data().databaseStatus().message());
        if (String.valueOf(dbStatus.get(MESSAGE)).isBlank()) {
            dbStatus.put(MESSAGE, "Structured financial planner report saved successfully");
        }
        report.setDatabaseStatus(json(dbStatus));
        report.setErrorMessage("");
        report = reports.save(report);
        saveGoals(report, request, planning);
        return report;
    }

    public void markFailed(long reportId, String status, String errorMessage, byte[] calculationJson) {
        FinancialPlannerReport report = load(reportId);
        ErrorClassifier.Detail detail = ErrorClassifier.classify(errorMessage);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("success", false);
        payload.put("provider", "tejas");
        payload.put("operation", report.getRequestType());
        payload.put("calculation_engine", ENGINE);
        payload.put("calculation_status", detail.httpStatus());
        payload.put("failed_module", detail.module());
        payload.put("error_code", detail.code());
        payload.put(MESSAGE, detail.message());
        if (calculationJson != null && calculationJson.length > 0) {
            payload.put("raw_response", text(calculationJson));
        }
        report.setStatus(status == null || status.isBlank() ? "planning_service_error" : status);
        report.setCalculationEngine(ENGINE);
        report.setCalculationStatusCode(detail.httpStatus());
        report.setCalculationErrorCode(detail.code());
        report.setCalculationErrorMessage(detail.message());
        report.setFailedModule(detail.module());
        report.setStorageStatus("calculation_failure_saved");
        report.setErrorMessage(detail.message());
        report.setCalculationPayload(json(payload));
        report.setResponsePayload("{}");
        report.setEmailStatus(json(emailStatus(false,
                "Report email not attempted because report generation failed", "")));
        report.setDatabaseStatus(json(databaseStatus(report, "Calculation failure stored successfully")));
        reports.save(report);
    }

    /**
     * Background step after {@code /report-json}: render the PDF from the
     * stored response, upload it and, when enabled, email it.
     */
    public void processPdf(long reportId) {
        FinancialPlannerReport report = load(reportId);
        report.setStatus("pdf_generation_in_progress");
        report.setPdfStatus("pdf_generation_in_progress");
        report.setErrorMessage("");
        report = reports.save(report);

        byte[] pdf;
        try {
            pdf = pdfGenerator.generate(report.getResponsePayload().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        } catch (PdfGenerationException e) {
            failBackground(report, "pdf_generation_failed", e.getMessage());
            throw e;
        }
        ReportStorage.StoredReport stored;
        try {
            stored = storage.upload(ReportFiles.storageName(clock, report.getId()), pdf);
        } catch (StorageException e) {
            failBackground(report, "pdf_upload_failed", e.getMessage());
            throw e;
        }
        report.setReportPdfPath(stored.key());
        report.setReportPdfUrl(stored.url());
        report.setStorageStatus("s3_uploaded");
        report.setStatus(PDF_GENERATED);
        report.setPdfStatus(PDF_GENERATED);
        report.setGeneratedAt(Instant.now(clock));
        report.setFailedModule("");
        report.setCalculationErrorMessage("");
        report.setErrorMessage("");
        report.setDatabaseStatus(json(databaseStatus(report, "Structured financial planner report saved successfully")));
        report.setEmailStatus(json(emailStatus(false, "Email sending skipped", "")));
        report = reports.save(report);
        LOG.info("financial planner PDF generated and uploaded, report_id={}", report.getId());

        if (backgroundEmailEnabled) {
            sendEmail(report, pdf);
        }
    }

    private void sendEmail(FinancialPlannerReport report, byte[] pdf) {
        try {
            mailer.sendReport(report.getEmail(), report.getFullName(), ReportFiles.ATTACHMENT_NAME, pdf);
        } catch (MailDeliveryException e) {
            report.setStatus("email_failed");
            report.setFailedModule("email_delivery");
            report.setErrorMessage(e.getMessage());
            report.setEmailStatus(json(emailStatus(false, "PDF uploaded to S3, but email sending failed",
                    e.getMessage())));
            reports.save(report);
            throw e;
        }
        report.setStatus("email_sent");
        report.setEmailStatus(json(emailStatus(true, "Report email accepted by SMTP server", "")));
        reports.save(report);
    }

    /** The background PDF job could not be queued; the row records it so the report can be retried. */
    public void markPdfNotQueued(long reportId) {
        failBackground(load(reportId), "pdf_generation_failed", "pdf generation: background job queue is full");
    }

    private void failBackground(FinancialPlannerReport report, String status, String message) {
        report.setStatus(status);
        report.setPdfStatus(status);
        report.setFailedModule("pdf_generation");
        report.setCalculationErrorCode(ErrorClassifier.PDF);
        if ("pdf_upload_failed".equals(status)) {
            report.setFailedModule("s3_storage");
            report.setCalculationErrorCode(ErrorClassifier.S3);
            report.setStorageStatus("pdf_upload_failed");
        }
        report.setCalculationErrorMessage(message);
        report.setErrorMessage(message);
        reports.save(report);
    }

    // ---- /report-pdf-direct ----

    /** Calculates and renders the PDF without storing anything. */
    public byte[] renderPdf(PlanningResponse planning) {
        return pdfGenerator.generate(bytes(StructuredReportMapper.toStructured(planning)));
    }

    public FinancialPlannerReport completeDirectPdf(long reportId, byte[] calculationJson, byte[] pdf) {
        FinancialPlannerReport report = load(reportId);
        ReportStorage.StoredReport stored;
        try {
            stored = storage.upload(ReportFiles.storageName(clock, reportId), pdf);
        } catch (StorageException e) {
            report.setStatus("pdf_upload_failed");
            report.setPdfStatus(PDF_GENERATED);
            report.setStorageStatus("s3_upload_failed");
            report.setErrorMessage(e.getMessage());
            reports.save(report);
            throw e;
        }
        report.setReportPdfUrl(stored.url());
        report.setReportPdfPath(stored.key());
        report.setStatus(PDF_GENERATED);
        report.setPdfStatus(PDF_GENERATED);
        report.setStorageStatus("s3_uploaded");
        report.setCalculationStatusCode(200);
        report.setCalculationErrorCode("");
        report.setCalculationErrorMessage("");
        report.setFailedModule("");
        report.setErrorMessage("");
        report.setCalculationPayload(text(calculationJson));
        report.setResponsePayload(text(calculationJson));
        report.setGeneratedAt(Instant.now(clock));
        report.setDatabaseStatus(json(databaseStatus(report, "Direct PDF generated and uploaded to S3 successfully")));
        return reports.save(report);
    }

    public void markDirectPdfFailed(long reportId, String errorMessage, byte[] calculationJson) {
        FinancialPlannerReport report = load(reportId);
        String message = errorMessage == null || errorMessage.isBlank()
                ? "Failed to generate financial planning PDF" : errorMessage;
        report.setStatus("pdf_generation_failed");
        report.setPdfStatus("pdf_generation_failed");
        report.setFailedModule("pdf_generation");
        report.setCalculationEngine(ENGINE);
        report.setCalculationStatusCode(200);
        report.setCalculationErrorCode(ErrorClassifier.PDF);
        report.setCalculationErrorMessage(message);
        report.setErrorMessage(message);
        if (calculationJson != null && calculationJson.length > 0) {
            report.setCalculationPayload(text(calculationJson));
        }
        report.setDatabaseStatus(json(databaseStatus(report, "PDF generation failure stored successfully")));
        reports.save(report);
    }

    // ---- /report ----

    /**
     * Synchronous flow: calculate, render, upload and email. The row is saved
     * first; each failure is recorded on it before the error is rethrown.
     */
    public GeneratedReport generateReport(FinancialPlannerRequest request, byte[] rawRequest)
            throws PlanningException {
        FinancialPlannerReport report = createRequest(0, request, rawRequest, REQUEST_TYPE_REPORT);
        Calculation calculation;
        try {
            calculation = calculate(request);
        } catch (PlanningException e) {
            report.setStatus("report_failed");
            report.setErrorMessage(e.getMessage());
            reports.save(report);
            throw e;
        }
        PlanningResponse planning = calculation.planning();
        applyPlanning(report, planning);
        report.setCalculationPayload(text(calculation.json()));
        report.setEmailStatus(json(planning.data().emailStatus()));
        report.setDatabaseStatus(json(planning.data().databaseStatus()));

        byte[] pdf;
        ReportStorage.StoredReport stored;
        try {
            pdf = renderPdf(planning);
            stored = storage.upload(ReportFiles.storageName(clock, report.getId()), pdf);
        } catch (PdfGenerationException | StorageException e) {
            report.setStatus("pdf_upload_failed");
            report.setPdfStatus("pdf_upload_failed");
            report.setStorageStatus("s3_upload_failed");
            report.setFailedModule("s3_storage");
            report.setErrorMessage(e.getMessage());
            reports.save(report);
            throw e;
        }
        report.setReportPdfUrl(stored.url());
        report.setReportPdfPath(stored.key());
        report.setPdfStatus(PDF_GENERATED);
        report.setStorageStatus("s3_uploaded");
        report.setStatus(PDF_GENERATED);
        report.setErrorMessage("");
        report = reports.save(report);

        String email = request.get(RequestField.EMAIL);
        try {
            mailer.sendReport(email, request.get(RequestField.FULL_NAME), ReportFiles.ATTACHMENT_NAME, pdf);
        } catch (MailDeliveryException e) {
            report.setStatus("email_failed");
            report.setFailedModule("email_delivery");
            report.setErrorMessage(e.getMessage());
            report.setEmailStatus(json(emailStatus(false, "PDF uploaded to S3, but email sending failed",
                    e.getMessage())));
            reports.save(report);
            throw new MailDeliveryException("send report email: " + e.getMessage(), e);
        }
        report.setStatus("email_sent");
        report.setFailedModule("");
        report.setEmailStatus(json(emailStatus(true, "Report email accepted by SMTP server", "")));
        report = reports.save(report);
        saveGoals(report, request, planning);
        return new GeneratedReport(report, planning, true, "Report email sent successfully to " + email + ".");
    }

    public void storeResponse(FinancialPlannerReport report, Object response) {
        report.setResponsePayload(json(response));
        reports.save(report);
    }

    // ---- reads ----

    public List<FinancialPlannerReport> listReports(long userId) {
        return reports.findByUserIdOrderByCreatedAtDesc(userId);
    }

    /** Downloads a stored PDF; the reference must be a .pdf key inside the configured folder. */
    public byte[] downloadPdf(String reference) {
        String key = ReportPaths.validStorageKey(reference, storage.folder());
        byte[] pdf = storage.download(key);
        if (pdf == null || pdf.length == 0) {
            throw new StorageException("empty PDF received from S3", null);
        }
        return pdf;
    }

    // ---- helpers ----

    private FinancialPlannerReport load(long reportId) {
        return reports.findById(reportId)
                .orElseThrow(() -> new IllegalStateException("report " + reportId + " not found in database store"));
    }

    private void applyPlanning(FinancialPlannerReport report, PlanningResponse planning) {
        PlanningResponse.Data data = planning.data();
        report.setScoreValue((long) data.score().value());
        report.setScoreLabel(FinancialScore.label(data.score().value()));
        report.setCalculationEngine(ENGINE);
        report.setCalculationEngineVersion(PlanningEngine.CALCULATION_ENGINE_VERSION);
        report.setAssumptionVersion(PlanningEngine.ASSUMPTION_VERSION);
        report.setResponseSchemaVersion(PlanningEngine.RESPONSE_SCHEMA_VERSION);
        report.setGoalTypeEngine(data.goalTypeEngine());
        report.setGeneratedAt(parseInstant(data.generatedAt()));
        report.setCommonRecommendationsTitle(data.commonRecommendationsTitle());
        report.setCommonRecommendationsSubtitle(data.commonRecommendationsSubtitle());
        report.setCommonRecommendations(json(data.commonRecommendations()));
        report.setPriorityRoadmap(json(data.priorityRoadmap()));
        report.setCompanyContact(json(data.companyContact()));
        report.setCustomer(json(data.customer()));
        report.setInsuranceInvestment(json(data.insuranceInvestment()));
    }

    private void saveGoals(FinancialPlannerReport report, FinancialPlannerRequest request,
                           PlanningResponse planning) {
        List<FinancialPlannerSelectedGoal> rows = SelectedGoalRows.build(report.getId(), request.selectedGoals(),
                planning.data().reports(), mapper);
        try {
            goals.saveAll(rows);
        } catch (RuntimeException e) {
            report.setStatus("goal_save_failed");
            report.setErrorMessage("selected goal rows could not be stored");
            reports.save(report);
            throw new IllegalStateException("store financial planner selected goals for report " + report.getId(),
                    e);
        }
    }

    private static Map<String, Object> databaseStatus(FinancialPlannerReport report, String message) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("id", report.getId());
        status.put(SAVED, true);
        status.put(MESSAGE, message == null ? "" : message);
        status.put("report_pdf_url", nullToEmpty(report.getReportPdfUrl()));
        status.put("report_pdf_path", nullToEmpty(report.getReportPdfPath()));
        return status;
    }

    private static Map<String, Object> emailStatus(boolean sent, String message, String error) {
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("sent", sent);
        status.put(MESSAGE, message);
        status.put("error", error);
        return status;
    }

    /** Email status as stored: guarantees sent, message and error keys. */
    static Map<String, Object> storedEmailStatus(Map<String, Object> value) {
        Map<String, Object> status = new LinkedHashMap<>(value == null ? Map.of() : value);
        status.putIfAbsent("sent", false);
        Object message = status.get(MESSAGE);
        if (message == null || message.toString().isBlank()) {
            boolean sent = String.valueOf(status.get("sent")).trim().toLowerCase(Locale.ROOT)
                    .matches("true|yes|1|sent");
            status.put(MESSAGE, sent ? "Report email sent successfully"
                    : "Report email was not sent by the structured JSON endpoint");
        }
        status.putIfAbsent("error", "");
        return status;
    }

    static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(value.trim()).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String text(byte[] json) {
        return new String(json, java.nio.charset.StandardCharsets.UTF_8);
    }

    private byte[] bytes(Object value) {
        try {
            return mapper.writeValueAsBytes(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("serialize response: " + e.getOriginalMessage(), e);
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("serialize stored value: " + e.getOriginalMessage(), e);
        }
    }
}
