package com.tejas.financialplanner.service.report;

import com.tejas.financialplanner.config.AsyncConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * Runs the PDF step of {@code /report-json} after the response is sent. Failures are already recorded on the report
 * row by {@link ReportService#processPdf}; here they are only logged.
 */
@Component
public class ReportPdfJob {

    private static final Logger LOG = LoggerFactory.getLogger(ReportPdfJob.class);

    private final ReportService service;

    public ReportPdfJob(ReportService service) {
        this.service = service;
    }

    @Async(AsyncConfig.REPORT_EXECUTOR)
    public void run(long reportId) {
        try {
            service.processPdf(reportId);
        } catch (RuntimeException e) {
            // Only the exception type is logged: a database error can quote stored values.
            LOG.error("background PDF generation or email delivery failed, report_id={}, cause={}", reportId,
                    e.getClass().getName());
        }
    }
}
