package com.tejas.financialplanner.util;

/** Reads and checks the X-User-ID header. */
public final class UserIds {

    public static final String HEADER = "X-User-ID";
    public static final String CODE = "INVALID_USER_ID";

    private UserIds() {
    }

    /** Thrown for a missing or malformed header; mapped to 400 INVALID_USER_ID. */
    public static final class InvalidUserIdException extends RuntimeException {
        InvalidUserIdException(String message) {
            super(message);
        }
    }

    public static long parse(String header) {
        String value = header == null ? "" : header.trim();
        if (value.isEmpty()) {
            throw new InvalidUserIdException("X-User-ID header is required");
        }
        long id;
        try {
            id = Long.parseUnsignedLong(value);
        } catch (NumberFormatException e) {
            throw new InvalidUserIdException("X-User-ID must be a valid positive integer");
        }
        if (id <= 0) {
            throw new InvalidUserIdException("X-User-ID must be a valid positive integer");
        }
        return id;
    }
}
