package com.tejas.financialplanner.util;

/** Masks personal data in list responses. */
public final class Masking {

    private static final String HIDDEN = "****";

    private Masking() {
    }

    public static String phone(String value) {
        String phone = value == null ? "" : value.trim();
        if (phone.length() < 4) {
            return HIDDEN;
        }
        return "*".repeat(phone.length() - 4) + phone.substring(phone.length() - 4);
    }

    public static String email(String value) {
        String email = value == null ? "" : value.trim();
        String[] parts = email.split("@", -1);
        if (parts.length != 2 || parts[0].isEmpty()) {
            return HIDDEN;
        }
        String name = parts[0];
        if (name.length() == 1) {
            return name + "***@" + parts[1];
        }
        if (name.length() == 2) {
            return name.charAt(0) + "***@" + parts[1];
        }
        return name.substring(0, 2) + "***@" + parts[1];
    }
}
