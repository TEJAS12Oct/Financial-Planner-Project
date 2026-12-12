package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.InsuranceType;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.util.Locale;
import java.util.OptionalDouble;

/** Existing-insurance rules (ports of validateInstantInsurance and validateExistingInsurance). */
final class InsuranceRules {

    static final String INSTANT_NOT_APPLICABLE = "insurance details are not applicable for instant goals; "
            + "insurance selections must be no/false/0 and cover amounts must be 0";

    /** A parsed yes/no selection; {@code provided} is false when the field was absent or empty. */
    record Selection(boolean selected, boolean provided) {
        static final Selection ABSENT = new Selection(false, false);
    }

    private InsuranceRules() {
    }

    /** Instant goals: nothing may be selected and every cover must be 0. */
    static void validateInstant(FinancialPlannerRequest request) throws ValidationException {
        for (InsuranceType type : InsuranceType.values()) {
            Selection selection;
            try {
                selection = parseSelection(request.insuranceFlag(type));
            } catch (IllegalArgumentException invalid) {
                throw new ValidationException(INSTANT_NOT_APPLICABLE);
            }
            String coverText = TextHelper.trim(request.get(type.coverField()));
            double cover = 0;
            if (!coverText.isEmpty()) {
                OptionalDouble parsed = NumberHelper.parseFloat(coverText);
                if (parsed.isEmpty()) {
                    throw new ValidationException(INSTANT_NOT_APPLICABLE);
                }
                cover = parsed.getAsDouble();
            }
            if ((selection.provided() && selection.selected()) || cover != 0) {
                throw new ValidationException(INSTANT_NOT_APPLICABLE);
            }
        }
    }

    /** Other flows: a selected insurance needs a positive cover; an unselected one needs 0. */
    static void validateExisting(FinancialPlannerRequest request) throws ValidationException {
        for (InsuranceType type : InsuranceType.values()) {
            String flag = type.flagName();
            String coverName = type.coverField().jsonName();
            Selection selection;
            try {
                selection = parseSelection(request.insuranceFlag(type));
            } catch (IllegalArgumentException invalid) {
                throw new ValidationException(flag + " must be one of: yes, no, true, false, 1, 0");
            }
            String coverText = TextHelper.trim(request.get(type.coverField()));
            double cover = 0;
            if (!coverText.isEmpty()) {
                OptionalDouble parsed = NumberHelper.parseFloat(coverText);
                if (parsed.isEmpty()) {
                    throw new ValidationException(coverName + " must be numeric");
                }
                cover = parsed.getAsDouble();
            }

            if (!selection.provided()) {
                if (cover > 0) {
                    throw new ValidationException(flag + " is required when " + coverName + " is greater than 0");
                }
                continue;
            }
            if (selection.selected() && cover <= 0) {
                throw new ValidationException(coverName + " must be greater than 0 when " + flag + " is selected");
            }
            if (!selection.selected() && cover != 0) {
                throw new ValidationException(coverName + " must be 0 when " + flag + " is not selected");
            }
        }
    }

    /**
     * Optional yes/no value: true/false, 1/0, or yes/no/y/n/true/false/1/0
     * text. Absent or empty means "not provided".
     *
     * @throws IllegalArgumentException for any other value
     */
    static Selection parseSelection(Object value) {
        if (value == null) {
            return Selection.ABSENT;
        }
        if (value instanceof Boolean flag) {
            return new Selection(flag, true);
        }
        if (value instanceof Double number) {
            if (number == 1) {
                return new Selection(true, true);
            }
            if (number == 0) {
                return new Selection(false, true);
            }
            throw new IllegalArgumentException("invalid boolean");
        }
        if (value instanceof String text) {
            return switch (TextHelper.trim(text).toLowerCase(Locale.ROOT)) {
                case "" -> Selection.ABSENT;
                case "true", "yes", "y", "1" -> new Selection(true, true);
                case "false", "no", "n", "0" -> new Selection(false, true);
                default -> throw new IllegalArgumentException("invalid boolean");
            };
        }
        throw new IllegalArgumentException("invalid boolean");
    }
}
