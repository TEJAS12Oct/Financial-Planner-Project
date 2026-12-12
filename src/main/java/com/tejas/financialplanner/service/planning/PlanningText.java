package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;

/** Customer-facing wording for timelines, durations and rates. */
final class PlanningText {

    private static final String NONE = "-";
    private static final String YEARS = " Years";

    private PlanningText() {
    }

    static String goalTypeLabel(String type) {
        String normalized = TextHelper.lowerTrim(type);
        if ("instant".equals(normalized)) {
            return "Instant Goal";
        }
        return PlanningMath.isLongType(normalized) ? "Long-Term Goal" : "Short-Term Goal";
    }

    static String priorityLabel(int index) {
        if (index == 0) {
            return "High";
        }
        return index < 3 ? "Medium" : "Normal";
    }

    /** "12% p.a." for whole numbers, otherwise two decimals. */
    static String percentPerYear(double value) {
        if (Math.abs(value - NumberHelper.round(value)) < 0.000001) {
            return NumberHelper.fixed(value, 0) + "% p.a.";
        }
        return NumberHelper.fixed(value, 2) + "% p.a.";
    }

    /** Instant goals in months; short and long goals in years (e.g. "2.5 Years"). */
    static String goalTimeline(String type, int months) {
        if (months <= 0) {
            return NONE;
        }
        if (TextHelper.lowerTrim(type).contains("instant")) {
            return months == 1 ? "1 Month" : months + " Months";
        }
        if (months % 12 == 0) {
            int years = months / 12;
            return years == 1 ? "1 Year" : years + YEARS;
        }
        String years = NumberHelper.fixed(months / 12.0, 1);
        years = trimRight(trimRight(years, '0'), '.');
        return years + YEARS;
    }

    static String duration(int months) {
        if (months <= 0) {
            return NONE;
        }
        int years = months / 12;
        int remainder = months % 12;
        if (years > 0 && remainder > 0) {
            return years + " Years " + remainder + " Months";
        }
        if (years > 0) {
            return years == 1 ? "1 Year" : years + YEARS;
        }
        return months == 1 ? "1 Month" : months + " Months";
    }

    static String achievable(int months, double savings) {
        return savings <= 0 ? "Not achievable with current savings" : duration(months);
    }

    static String extraTime(int months) {
        return months <= 0 ? "No extra time required" : duration(months);
    }

    /** Removes every trailing {@code c}. */
    private static String trimRight(String value, char c) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == c) {
            end--;
        }
        return value.substring(0, end);
    }
}
