package com.tejas.financialplanner.exception;

/**
 * An email could not be sent. Messages name the failed stage ("send SMTP
 * message: ...") and never contain email addresses.
 */
public class MailDeliveryException extends RuntimeException {

    public MailDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }
}
