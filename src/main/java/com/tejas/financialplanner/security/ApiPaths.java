package com.tejas.financialplanner.security;

import jakarta.servlet.http.HttpServletRequest;

/** Route prefixes the filters apply to. */
final class ApiPaths {

    static final String API = "/api/tejas-financial-planner";
    static final String REPORTS = API + "/reports/";
    static final String SMTP_STATUS = API + "/smtp-status";
    static final String TEST_EMAIL = API + "/test-email";
    static final java.util.Set<String> RATE_LIMITED =
            java.util.Set.of(API + "/report", API + "/report-json", API + "/report-pdf-direct");

    private ApiPaths() {
    }

    /** Request path without the servlet context path. */
    static String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        return context != null && !context.isEmpty() && uri.startsWith(context) ? uri.substring(context.length())
                : uri;
    }

    static boolean isSignedDownload(HttpServletRequest request) {
        return "GET".equals(request.getMethod()) && path(request).startsWith(REPORTS)
                && path(request).length() > REPORTS.length();
    }

    static boolean isDocs(String path) {
        return path.contains("/apidocs") || path.contains("/swagger-ui") || path.contains("openapi.json")
                || path.contains("/v3/api-docs");
    }
}
