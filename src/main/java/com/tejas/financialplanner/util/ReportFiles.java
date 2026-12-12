package com.tejas.financialplanner.util;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

/**
 * Names for stored report PDFs and for the email attachment. These names
 * contain no personal data, and the random part keeps object keys unguessable.
 */
public final class ReportFiles {

    public static final String ATTACHMENT_NAME = "Tejas_Financial_Planning_Report.pdf";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss", Locale.ROOT);

    private ReportFiles() {
    }

    public static String storageName(Clock clock, long reportId) {
        String random = UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return LocalDateTime.now(clock).format(STAMP) + "_report-" + reportId + "_" + random
                + "_Financial_Planning_Report.pdf";
    }
}
