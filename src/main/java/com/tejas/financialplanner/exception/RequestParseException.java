package com.tejas.financialplanner.exception;

/**
 * The request body could not be turned into a {@link FinancialPlannerRequest}.
 * Messages name fields but never echo submitted values.
 */
public class RequestParseException extends Exception {

    public RequestParseException(String message) {
        super(message);
    }
}
