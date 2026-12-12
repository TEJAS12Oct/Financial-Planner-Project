package com.tejas.financialplanner.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.OptionalDouble;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * Number parsing and formatting with exact, predictable output.
 *
 * <p>"NaN", "Inf", hex floats and underscore separators are rejected, so a
 * value such as {@code "NaN"} can never pass a range check.
 */
public final class NumberHelper {

    private static final Pattern DECIMAL = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");
    private static final Pattern INTEGER = Pattern.compile("[+-]?\\d+");

    private NumberHelper() {
    }

    /** Parses finite decimal input; empty when invalid. */
    public static OptionalDouble parseFloat(String text) {
        if (text == null || !DECIMAL.matcher(text).matches()) {
            return OptionalDouble.empty();
        }
        double value = Double.parseDouble(text);
        return Double.isFinite(value) ? OptionalDouble.of(value) : OptionalDouble.empty();
    }

    /** Trims, parses, and returns 0 for anything invalid. */
    public static double parseOrZero(String text) {
        return text == null ? 0 : parseFloat(text.strip()).orElse(0);
    }

    /** ASCII digits with optional sign, 64-bit range. */
    public static OptionalLong parseInt(String text) {
        if (text == null || !INTEGER.matcher(text).matches()) {
            return OptionalLong.empty();
        }
        try {
            return OptionalLong.of(Long.parseLong(text));
        } catch (NumberFormatException overflow) {
            return OptionalLong.empty();
        }
    }

    /** Like {@link #parseInt} but returns 0 when invalid, as used by the engine. */
    public static long parseIntOrZero(String text) {
        return text == null ? 0 : parseInt(text.strip()).orElse(0);
    }

    /** Rounds halves away from zero. */
    public static double round(double value) {
        if (!Double.isFinite(value)) {
            return value;
        }
        double magnitude = Math.abs(value);
        double whole = Math.floor(magnitude);
        if (magnitude - whole >= 0.5) {
            whole += 1;
        }
        return Math.copySign(whole, value);
    }

    /**
     * Fixed decimals: rounds the exact binary value half-to-even, unlike
     * {@code String.format}, which rounds the shortest decimal text half-up
     * (so 1.005 gives "1.00" here but "1.01" with {@code String.format}).
     */
    public static String fixed(double value, int decimals) {
        return new BigDecimal(value).setScale(decimals, RoundingMode.HALF_EVEN).toPlainString();
    }

    /**
     * Short form: the shortest exact digits,
     * using exponent form when the decimal exponent is below -4 or at least 6,
     * for example 1000000 gives "1e+06" and 2500000 gives "2.5e+06".
     */
    public static String formatDefault(double value) {
        if (value == 0) {
            return Double.doubleToRawLongBits(value) < 0 ? "-0" : "0";
        }
        BigDecimal shortest = new BigDecimal(Double.toString(Math.abs(value))).stripTrailingZeros();
        String digits = shortest.unscaledValue().toString();
        int exponent = digits.length() - 1 - shortest.scale();
        String sign = value < 0 ? "-" : "";

        if (exponent < -4 || exponent >= 6) {
            String mantissa = digits.length() == 1 ? digits : digits.charAt(0) + "." + digits.substring(1);
            String expSign = exponent < 0 ? "-" : "+";
            String expDigits = String.valueOf(Math.abs(exponent));
            return sign + mantissa + "e" + expSign + (expDigits.length() < 2 ? "0" + expDigits : expDigits);
        }
        return sign + shortest.toPlainString();
    }

    /**
     * A number that Jackson writes as plain JSON: shortest digits, no trailing ".0" and no exponent, so 9520000
     * is written as 9520000 (a Java double would be 9520000.0, and 19800000
     * would be 1.98E7). Exact for 1e-6 &lt;= |value| &lt; 1e21 and for 0, which
     * covers every rupee amount; outside that range it gives an exponent form
     * such as 1E-7.
     *
     * @throws IllegalArgumentException for NaN or infinity, which JSON cannot hold
     */
    public static BigDecimal jsonNumber(double value) {
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("JSON numbers must be finite");
        }
        if (value == 0) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(BigDecimal.valueOf(value).stripTrailingZeros().toPlainString());
    }

    /**
     * Rounds to whole rupees and groups digits in the
     * Indian style, for example 1234567 gives "₹12,34,567".
     */
    public static String formatInr(double value) {
        long rupees = (long) round(value);
        String sign = "";
        if (rupees < 0) {
            sign = "-";
            rupees = -rupees;
        }
        String digits = Long.toString(rupees);
        if (digits.length() <= 3) {
            return sign + "₹" + digits;
        }
        String last = digits.substring(digits.length() - 3);
        StringBuilder head = new StringBuilder(digits.substring(0, digits.length() - 3));
        StringBuilder grouped = new StringBuilder();
        while (head.length() > 2) {
            grouped.insert(0, "," + head.substring(head.length() - 2));
            head.setLength(head.length() - 2);
        }
        grouped.insert(0, head);
        return sign + "₹" + grouped + "," + last;
    }
}
