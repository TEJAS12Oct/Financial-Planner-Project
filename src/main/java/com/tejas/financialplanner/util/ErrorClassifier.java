package com.tejas.financialplanner.util;

import java.util.Locale;

/** Maps an error message to an HTTP status, error code and module. */
public final class ErrorClassifier {

    public static final String VALIDATION = "VAL_001";
    public static final String CALCULATION = "FP_CALC_001";
    public static final String RESPONSE = "FP_RESPONSE_ERROR";
    public static final String STORAGE = "FP_STORAGE_ERROR";
    public static final String PDF = "FP_REPORT_001";
    public static final String S3 = "FP_STORAGE_001";
    public static final String EMAIL = "FP_EMAIL_001";

    private static final String DEFAULT_MESSAGE = "Financial planner operation failed";

    /** Classification result. */
    public record Detail(int httpStatus, String code, String message, String module) {
    }

    private ErrorClassifier() {
    }

    /** Exception types only: database and SDK messages can quote stored values. */
    public static String cause(Throwable e) {
        StringBuilder chain = new StringBuilder(e.getClass().getName());
        for (Throwable c = e.getCause(); c != null && c != c.getCause(); c = c.getCause()) {
            chain.append(" <- ").append(c.getClass().getName());
        }
        return chain.toString();
    }

    public static Detail classify(String errorMessage) {
        String message = errorMessage == null || errorMessage.isBlank() ? DEFAULT_MESSAGE : errorMessage.trim();
        String lower = message.toLowerCase(Locale.ROOT);
        if (containsAny(lower, "validation", "selected_goals_json", "monthly_", "marital_status", "spouse_",
                "children_count")) {
            return new Detail(400, VALIDATION, message, "input_validation");
        }
        if (lower.contains("goal")) {
            return new Detail(400, VALIDATION, message, "goal_validation");
        }
        if (containsAny(lower, "pdf", "render", "report filename")) {
            return new Detail(500, PDF, message, "pdf_generation");
        }
        if (containsAny(lower, "s3", "upload", "object storage")) {
            return new Detail(500, S3, message, "s3_storage");
        }
        if (containsAny(lower, "email", "smtp")) {
            return new Detail(500, EMAIL, message, "email_delivery");
        }
        if (containsAny(lower, "serialize", "marshal")) {
            return new Detail(500, RESPONSE, message, "response_serialization");
        }
        if (containsAny(lower, "database", "store", "repository")) {
            return new Detail(500, STORAGE, message, "database");
        }
        return new Detail(500, CALCULATION, message, engineModule(lower));
    }

    private static String engineModule(String lower) {
        if (lower.contains("feasibility")) {
            return "feasibility_engine";
        }
        if (lower.contains("score")) {
            return "score_engine";
        }
        if (lower.contains("insurance")) {
            return "insurance_engine";
        }
        if (containsAny(lower, "allocation", "investment")) {
            return "investment_allocation_engine";
        }
        if (lower.contains("recommend")) {
            return "recommendation_engine";
        }
        if (containsAny(lower, "profile", "cashflow")) {
            return "profile_cashflow_engine";
        }
        return "tejas_planning_engine";
    }

    private static boolean containsAny(String text, String... parts) {
        for (String part : parts) {
            if (text.contains(part)) {
                return true;
            }
        }
        return false;
    }
}
