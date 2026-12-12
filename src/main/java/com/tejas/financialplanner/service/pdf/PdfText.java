package com.tejas.financialplanner.service.pdf;

import com.tejas.financialplanner.util.NumberHelper;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Value lookup and formatting helpers for the PDF. */
final class PdfText {

    private static final Pattern AMOUNT = Pattern.compile("(?:Rs\\.?|₹)?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)");
    private static final DateTimeFormatter IST_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy hh:mm:ss a 'IST'", Locale.ENGLISH);
    private static final ZoneOffset IST = ZoneOffset.ofHoursMinutes(5, 30);

    private PdfText() {
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    @SuppressWarnings("unchecked")
    static List<Object> asList(Object value) {
        return value instanceof List<?> list ? (List<Object>) list : List.of();
    }

    /** Text of a JSON value; whole numbers have no decimal part. */
    static String text(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof Double || value instanceof Float) {
            return NumberHelper.formatDefault(((Number) value).doubleValue());
        }
        return value.toString();
    }

    static String valueOr(Object value, String fallback) {
        String text = text(value).trim();
        return text.isEmpty() ? fallback : text;
    }

    /** First non-blank value among the keys. */
    static Object firstValue(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Object value = map.get(key);
            if (value != null && !text(value).trim().isEmpty()) {
                return value;
            }
        }
        return null;
    }

    /** The embedded font has no rupee sign; typographic punctuation is simplified. */
    static String safe(String value) {
        return value.replace("₹", "Rs. ").replace("•", "-").replace("–", "-").replace("—", "-")
                .replace("’", "'").replace("“", "\"").replace("”", "\"");
    }

    static String trimSuffix(String value, String suffix) {
        return value.endsWith(suffix) ? value.substring(0, value.length() - suffix.length()) : value;
    }

    static String generatedAtIst(Object value) {
        String raw = text(value).trim();
        if (raw.isEmpty() || "-".equals(raw)) {
            return "-";
        }
        try {
            return OffsetDateTime.parse(raw).withOffsetSameInstant(IST).format(IST_FORMAT);
        } catch (DateTimeParseException e) {
            return raw;
        }
    }

    static int scoreAsInt(Object value) {
        if (value instanceof Number number) {
            return (int) NumberHelper.round(number.doubleValue());
        }
        return (int) NumberHelper.round(NumberHelper.parseOrZero(text(value)));
    }

    /** Income, expenses and savings from the customer block, or from the summary text when absent. */
    static double[] cashflow(Map<String, Object> data) {
        Map<String, Object> customer = asMap(data.get("customer"));
        double income = amount(firstValue(customer, "monthly_income", "monthlyIncome", "Monthly Income"));
        double expenses = amount(firstValue(customer, "monthly_expenses", "monthlyExpenses", "Monthly Expenses"));
        double savings = amount(firstValue(customer, "monthly_savings", "monthlySavings", "Monthly Savings"));
        if (income > 0 || expenses > 0 || savings > 0) {
            return new double[] {income, expenses, savings};
        }
        for (Object point : asList(asMap(data.get("summary")).get("points"))) {
            String text = text(point).toLowerCase(Locale.ROOT);
            List<String> amounts = new ArrayList<>();
            Matcher matcher = AMOUNT.matcher(text);
            while (matcher.find()) {
                amounts.add(matcher.group(1));
            }
            if (text.contains("monthly income") && !amounts.isEmpty()) {
                income = parseAmount(amounts.get(0));
            }
            if (text.contains("monthly expenses") && !amounts.isEmpty()) {
                expenses = parseAmount(amounts.get(0));
                if (amounts.size() > 1) {
                    savings = parseAmount(amounts.get(1));
                }
            }
        }
        return new double[] {income, expenses, savings};
    }

    static double amount(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        String text = text(value).trim().replace("₹", "").replace("Rs.", "").replace("Rs", "").replace(",", "")
                .trim();
        return NumberHelper.parseOrZero(text);
    }

    private static double parseAmount(String text) {
        return NumberHelper.parseOrZero(text.replace(",", ""));
    }

    /** Adds the remaining-funds figure to the expenses/savings point when it is missing. */
    static List<Object> summaryPointsWithRemainingFunds(Map<String, Object> data) {
        List<Object> points = asList(asMap(data.get("summary")).get("points"));
        if (points.isEmpty()) {
            return points;
        }
        double[] cashflow = cashflow(data);
        double remaining = Math.max(cashflow[0] - cashflow[1] - cashflow[2], 0);
        List<Object> updated = new ArrayList<>();
        for (Object point : points) {
            String text = text(point).trim();
            String lower = text.toLowerCase(Locale.ROOT);
            if (lower.contains("monthly expenses") && lower.contains("monthly savings")
                    && !lower.contains("remaining funds")) {
                text = trimSuffix(text, ".") + ", and remaining funds are Rs. " + indianAmount(remaining) + ".";
            }
            updated.add(text);
        }
        return updated;
    }

    /** Donut chart segments: income, expenses, savings, remaining. */
    static double[] donutParts(double income, double expenses, double savings) {
        double in = income <= 0 ? expenses + savings : income;
        if (in <= 0) {
            in = 1;
        }
        double out = Math.max(expenses, 0);
        double saved = Math.max(savings, 0);
        double remaining = Math.max(in - out - saved, 0);
        if (out + saved + remaining <= 0) {
            out = in * 0.6;
            saved = in * 0.3;
            remaining = in - out - saved;
        }
        return new double[] {in, out, saved, remaining};
    }

    /** Indian digit grouping without a currency sign, e.g. 1,23,456. */
    static String indianAmount(double value) {
        long n = (long) NumberHelper.round(value);
        String sign = n < 0 ? "-" : "";
        String digits = Long.toString(Math.abs(n));
        if (digits.length() <= 3) {
            return sign + digits;
        }
        String last = digits.substring(digits.length() - 3);
        StringBuilder rest = new StringBuilder(digits.substring(0, digits.length() - 3));
        List<String> groups = new ArrayList<>();
        while (rest.length() > 2) {
            groups.add(0, rest.substring(rest.length() - 2));
            rest.setLength(rest.length() - 2);
        }
        if (!rest.isEmpty()) {
            groups.add(0, rest.toString());
        }
        return sign + String.join(",", groups) + "," + last;
    }
}
