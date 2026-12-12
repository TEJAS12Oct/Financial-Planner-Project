package com.tejas.financialplanner.exception;

/** Encryption or decryption of personal data failed. Messages never contain the data. */
public class PiiCryptoException extends RuntimeException {

    public PiiCryptoException(String message, Throwable cause) {
        super(message, cause);
    }
}
