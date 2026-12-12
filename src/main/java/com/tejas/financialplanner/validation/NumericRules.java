package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import static com.tejas.financialplanner.dto.request.RequestField.*;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Set;

/** Number-format and range rules (ports of validateNonNegativeNumbers and validateAssumptionRanges). */
final class NumericRules {

    private static final Set<RequestField> WHOLE_NUMBERS =
            Set.of(DEPENDENTS, CHILDREN_COUNT, EDUCATION_1_TARGET_AGE, MARRIAGE_1_TARGET_AGE);

    private static final List<RequestField> NUMERIC_FIELDS = List.of(
            DEPENDENTS, CHILDREN_COUNT, MONTHLY_INCOME, MONTHLY_EXPENSES, MONTHLY_SAVINGS, SPOUSE_INCOME,
            EXISTING_LIFE_TERM_COVER, EXISTING_HEALTH_COVER, EXISTING_CRITICAL_COVER, EXISTING_PERSONAL_COVER,
            EDUCATION_1_INFLATION, EDUCATION_1_LUMPSUM_RETURN, EDUCATION_1_SIP_RETURN, EDUCATION_1_TARGET_AGE,
            MARRIAGE_1_INFLATION, MARRIAGE_1_LUMPSUM_RETURN, MARRIAGE_1_SIP_RETURN, MARRIAGE_1_TARGET_AGE,
            RETIREMENT_INFLATION, RETIREMENT_PRE_RETURN, RETIREMENT_POST_RETURN,
            WEALTH_INFLATION, WEALTH_LUMPSUM_RETURN, WEALTH_SIP_RETURN,
            GENERIC_GOAL_INFLATION, GENERIC_GOAL_LUMPSUM_RETURN, GENERIC_GOAL_SIP_RETURN);

    // Checked in this fixed order, so with several bad values the same one is
    // always reported.
    private static final List<RequestField> INFLATION_FIELDS = List.of(
            EDUCATION_1_INFLATION, MARRIAGE_1_INFLATION, RETIREMENT_INFLATION, WEALTH_INFLATION,
            GENERIC_GOAL_INFLATION);
    private static final List<RequestField> RETURN_FIELDS = List.of(
            EDUCATION_1_LUMPSUM_RETURN, EDUCATION_1_SIP_RETURN, MARRIAGE_1_LUMPSUM_RETURN, MARRIAGE_1_SIP_RETURN,
            RETIREMENT_PRE_RETURN, RETIREMENT_POST_RETURN, WEALTH_LUMPSUM_RETURN, WEALTH_SIP_RETURN,
            GENERIC_GOAL_LUMPSUM_RETURN, GENERIC_GOAL_SIP_RETURN);
    private static final List<RequestField> TARGET_AGE_FIELDS = List.of(EDUCATION_1_TARGET_AGE, MARRIAGE_1_TARGET_AGE);

    private static final double MAX_INFLATION = 20;
    private static final double MAX_RETURN = 50;
    private static final double MAX_TARGET_AGE = 100;

    private NumericRules() {
    }

    /** Every numeric field, when present, must be a non-negative number with at most 2 decimals. */
    static void validateNonNegative(FinancialPlannerRequest request) throws ValidationException {
        for (RequestField field : NUMERIC_FIELDS) {
            String value = TextHelper.trim(request.get(field));
            if (value.isEmpty()) {
                continue;
            }
            int dot = value.indexOf('.');
            if (dot >= 0 && stripTrailingZeros(value.substring(dot + 1)).length() > 2) {
                throw new ValidationException(field.jsonName() + " can have maximum 2 decimal places");
            }
            OptionalDouble number = NumberHelper.parseFloat(value);
            if (number.isEmpty()) {
                throw new ValidationException(field.jsonName() + " must be numeric");
            }
            if (number.getAsDouble() < 0) {
                throw new ValidationException(field.jsonName() + " cannot be negative");
            }
            if (WHOLE_NUMBERS.contains(field) && !isWhole(number.getAsDouble())) {
                throw new ValidationException(field.jsonName() + " must be a whole number");
            }
        }
    }

    static void validateAssumptionRanges(FinancialPlannerRequest request) throws ValidationException {
        for (RequestField field : INFLATION_FIELDS) {
            validateOptionalRange(field, request.get(field), 0, MAX_INFLATION, false);
        }
        for (RequestField field : RETURN_FIELDS) {
            validateOptionalRange(field, request.get(field), 0, MAX_RETURN, false);
        }
        for (RequestField field : TARGET_AGE_FIELDS) {
            String value = TextHelper.trim(request.get(field));
            if (!value.isEmpty() && !"0".equals(value)) {
                validateOptionalRange(field, value, 1, MAX_TARGET_AGE, true);
            }
        }
    }

    private static void validateOptionalRange(RequestField field, String raw, double min, double max,
                                              boolean wholeNumber) throws ValidationException {
        String value = TextHelper.trim(raw);
        if (value.isEmpty()) {
            return;
        }
        OptionalDouble parsed = NumberHelper.parseFloat(value);
        if (parsed.isEmpty()) {
            throw new ValidationException(field.jsonName() + " must be numeric");
        }
        double number = parsed.getAsDouble();
        if (wholeNumber && !isWhole(number)) {
            throw new ValidationException(field.jsonName() + " must be a whole number");
        }
        if (number < min || number > max) {
            throw new ValidationException(field.jsonName() + " must be between "
                    + NumberHelper.fixed(min, 0) + " and " + NumberHelper.fixed(max, 0));
        }
    }

    /** Parses trimmed text, treating "" as 0. */
    static double valueOrZero(FinancialPlannerRequest request, RequestField field) {
        return NumberHelper.parseOrZero(request.get(field));
    }

    /** True when the number has no fractional part. */
    static boolean isWhole(double number) {
        return number == (double) (long) number;
    }

    private static String stripTrailingZeros(String fraction) {
        int end = fraction.length();
        while (end > 0 && fraction.charAt(end - 1) == '0') {
            end--;
        }
        return fraction.substring(0, end);
    }
}
