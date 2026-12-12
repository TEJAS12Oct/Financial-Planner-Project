package com.tejas.financialplanner.util;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** DD/MM/YYYY date parsing and the age rule used by the planner. */
public final class DateHelper {

    private static final Pattern DD_MM_YYYY = Pattern.compile("(\\d{2})/(\\d{2})/(\\d{4})");

    private DateHelper() {
    }

    /**
     * Exactly two-digit day
     * and month, four-digit year, and a real calendar date.
     */
    public static Optional<LocalDate> parseDdMmYyyy(String text) {
        if (text == null) {
            return Optional.empty();
        }
        Matcher matcher = DD_MM_YYYY.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.of(
                    Integer.parseInt(matcher.group(3)),
                    Integer.parseInt(matcher.group(2)),
                    Integer.parseInt(matcher.group(1))));
        } catch (DateTimeException invalidDate) {
            return Optional.empty();
        }
    }

    /**
     * Age rule: years between the
     * dates, minus one if today's day-of-year is before the birth day-of-year.
     * Around birthdays in leap years this can be one day off from a calendar
     * age; correcting it is a separate, deliberate change.
     */
    public static int ageOn(LocalDate birthDate, LocalDate today) {
        int age = today.getYear() - birthDate.getYear();
        if (today.getDayOfYear() < birthDate.getDayOfYear()) {
            age--;
        }
        return age;
    }
}
