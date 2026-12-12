package com.tejas.financialplanner.exception;

/**
 * A request broke a business rule. The message is safe to return to the
 * client: it names fields and limits but does not echo personal data.
 */
public class ValidationException extends Exception {

    public ValidationException(String message) {
        super(message);
    }
}
