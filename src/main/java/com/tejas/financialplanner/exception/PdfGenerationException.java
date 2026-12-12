package com.tejas.financialplanner.exception;

/** The report PDF could not be produced. Messages start with "pdf generation" so errors classify as PDF failures. */
public class PdfGenerationException extends RuntimeException {

    public PdfGenerationException(String message, Throwable cause) {
        super(message, cause);
    }
}
