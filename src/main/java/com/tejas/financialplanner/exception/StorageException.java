package com.tejas.financialplanner.exception;

/** Upload or download of a report PDF failed. */
public class StorageException extends RuntimeException {

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
