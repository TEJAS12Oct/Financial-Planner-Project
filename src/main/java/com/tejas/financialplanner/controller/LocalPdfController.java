package com.tejas.financialplanner.controller;

import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.service.report.ReportService;
import com.tejas.financialplanner.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Local testing only: calculates the plan and returns the PDF in the response.
 * Nothing is stored, uploaded or emailed. Exists only in the "local" profile.
 */
@RestController
@Profile("local")
@Tag(name = "Local testing", description = "Available only with the local profile.")
public class LocalPdfController {

    static final String FILENAME = "Tejas_Financial_Planning_Report.pdf";

    private final ReportRequests requests;
    private final ReportService service;

    public LocalPdfController(ReportRequests requests, ReportService service) {
        this.requests = requests;
        this.service = service;
    }

    @Operation(operationId = "post_local_report_pdf_download",
            summary = "Generate the report PDF and download it (local profile only)")
    @PostMapping(value = "/api/tejas-financial-planner/local/report-pdf",
            produces = {MediaType.APPLICATION_PDF_VALUE, MediaType.APPLICATION_JSON_VALUE})
    public ResponseEntity<?> reportPdf(@RequestBody(required = false) byte[] body) {
        FinancialPlannerRequest request = requests.read(body);
        byte[] pdf;
        try {
            pdf = service.renderPdf(service.calculate(request).planning());
        } catch (PlanningException e) {
            ErrorClassifier.Detail detail = ErrorClassifier.classify(e.getMessage());
            return ResponseEntity.status(detail.httpStatus()).contentType(MediaType.APPLICATION_JSON)
                    .body(ApiResponse.error(detail.code(), detail.message()));
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(FILENAME).build()
                        .toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(pdf);
    }
}
