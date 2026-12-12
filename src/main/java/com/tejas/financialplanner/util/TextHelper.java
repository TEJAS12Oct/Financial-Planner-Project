package com.tejas.financialplanner.util;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Null-safe string helpers. */
public final class TextHelper {

    private TextHelper() {
    }

    /** Trims Unicode spaces, treating null as empty. */
    public static String trim(String value) {
        if (value == null) {
            return "";
        }
        int start = 0;
        int end = value.length();
        while (start < end && isSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    /**
     * Whitespace test. Unlike {@code strip()}, this also
     * treats U+00A0 (no-break space) and U+0085 as spaces.
     */
    static boolean isSpace(char c) {
        if (c <= 0xFF) {
            return c == ' ' || (c >= '\t' && c <= '\r') || c == 0x85 || c == 0xA0;
        }
        return c == 0x1680 || (c >= 0x2000 && c <= 0x200A) || c == 0x2028 || c == 0x2029
                || c == 0x202F || c == 0x205F || c == 0x3000;
    }

    /** Trimmed and lower-cased. */
    public static String lowerTrim(String value) {
        return trim(value).toLowerCase(Locale.ROOT);
    }

    public static boolean isBlank(String value) {
        return trim(value).isEmpty();
    }

    /** The length in UTF-8 bytes, not characters. */
    public static int byteLength(String value) {
        return value == null ? 0 : value.getBytes(StandardCharsets.UTF_8).length;
    }
}
