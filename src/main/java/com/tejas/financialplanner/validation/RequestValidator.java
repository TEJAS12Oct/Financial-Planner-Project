package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import static com.tejas.financialplanner.dto.request.RequestField.*;
import static com.tejas.financialplanner.util.TextHelper.isBlank;
import static com.tejas.financialplanner.util.TextHelper.trim;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.GoalFlow;
import com.tejas.financialplanner.service.planning.RequestNormalizer;
import com.tejas.financialplanner.util.DateHelper;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.time.Clock;
import java.time.LocalDate;
import java.util.OptionalLong;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Validates a financial planner request. Rules are checked in a fixed
 * order, so the same request always reports the same first error.
 * The request passed in is not changed.
 */
@Component
public class RequestValidator {

    private static final Pattern PHONE = Pattern.compile("^[6-9][0-9]{9}$");
    private static final String SINGLE = "single";
    private static final String MARRIED = "married";
    private static final int MIN_ADULT_AGE = 18;
    private static final int MAX_AGE = 100;
    private static final int MIN_YEAR = 1900;
    private static final double MIN_MONTHLY_INCOME = 10_000;
    private static final int MAX_TEXT_BYTES = 100;

    private final Clock clock;

    public RequestValidator(Clock clock) {
        this.clock = clock;
    }

    public void validate(FinancialPlannerRequest original) throws ValidationException {
        FinancialPlannerRequest request = original.copy();
        RequestNormalizer.mergeChildAliases(request);
        if (request.selectedGoals().isEmpty()) {
            throw new ValidationException("selected_goals_json must contain at least one goal");
        }
        GoalRules.validateModeAndTypes(request);
        String flow = GoalFlow.effectiveFlow(request);
        GoalFlow.applyFamilyDefaults(request);
        boolean instant = GoalFlow.INSTANT.equals(flow);
        LocalDate today = LocalDate.now(clock);

        validateIdentity(request);
        int age = validateCustomerAge(request, today);
        validateCity(request);
        validateFamilyFieldsForFlow(request, flow);
        validateProfileChoices(request, instant);
        validateCashflowPresent(request);
        NumericRules.validateNonNegative(request);
        if (NumericRules.valueOrZero(request, MONTHLY_INCOME) < MIN_MONTHLY_INCOME) {
            throw new ValidationException("monthly_income must be at least 10000");
        }

        int spouseAge = instant ? 0 : validateMaritalDetails(request, today);
        validateChildren(request, instant, age, spouseAge, today);

        if (instant) {
            InsuranceRules.validateInstant(request);
        } else {
            InsuranceRules.validateExisting(request);
        }
        NumericRules.validateAssumptionRanges(request);
        validateCashflowTotals(request);
        GoalRules.validateSelectedGoals(request.selectedGoals());
    }

    private static void validateIdentity(FinancialPlannerRequest request) throws ValidationException {
        String fullName = request.get(FULL_NAME);
        int nameBytes = TextHelper.byteLength(fullName);
        if (nameBytes < 3 || nameBytes > MAX_TEXT_BYTES) {
            throw new ValidationException("full_name must be between 3 and 100 characters");
        }
        if (!ChildRules.NAME.matcher(fullName).matches()) {
            throw new ValidationException("full_name may contain only letters, spaces, apostrophes, dots, and hyphens");
        }
        if (!PHONE.matcher(request.get(CONTACT)).matches()) {
            throw new ValidationException("contact must be valid 10 digit Indian mobile number");
        }
        if (!EmailAddresses.isValid(request.get(EMAIL))) {
            throw new ValidationException("email must be valid");
        }
    }

    private static int validateCustomerAge(FinancialPlannerRequest request, LocalDate today) throws ValidationException {
        LocalDate dob = DateHelper.parseDdMmYyyy(request.get(DOB))
                .orElseThrow(() -> new ValidationException("dob must be in DD/MM/YYYY format"));
        if (dob.getYear() < MIN_YEAR || dob.isAfter(today)) {
            throw new ValidationException("dob year must be between 1900 and current year and cannot be future date");
        }
        int age = DateHelper.ageOn(dob, today);
        if (age < MIN_ADULT_AGE || age > MAX_AGE) {
            throw new ValidationException("customer age calculated from dob must be between 18 and 100 years");
        }
        return age;
    }

    private static void validateCity(FinancialPlannerRequest request) throws ValidationException {
        String city = request.get(CITY);
        if (isBlank(city)) {
            throw new ValidationException("city is required");
        }
        int cityBytes = TextHelper.byteLength(city);
        if (cityBytes < 2 || cityBytes > MAX_TEXT_BYTES) {
            throw new ValidationException("city must be between 2 and 100 characters");
        }
    }

    private static void validateFamilyFieldsForFlow(FinancialPlannerRequest request, String flow)
            throws ValidationException {
        if (GoalFlow.INSTANT.equals(flow) && hasFamilyDetails(request)) {
            throw new ValidationException("Family details are not applicable for instant goals. marital_status and "
                    + "child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be "
                    + "empty or 0");
        }
        if (GoalFlow.EXPLORER.equals(flow) && isBlank(request.get(DEPENDENTS))) {
            throw new ValidationException(
                    "dependents is required when selected goals contain multiple goal types (Explorer flow)");
        }
        if (Set.of(GoalFlow.SHORT, GoalFlow.LONG, GoalFlow.EXPLORER).contains(flow)
                && isBlank(request.get(CHILDREN_COUNT))) {
            throw new ValidationException(
                    "children_count is required for short-term, long-term, and Explorer flows; 0 is allowed");
        }
        String dependents = trim(request.get(DEPENDENTS));
        if (!dependents.isEmpty() && NumberHelper.parseInt(dependents).isEmpty()) {
            throw new ValidationException("dependents must be a whole number");
        }
    }

    private static boolean hasFamilyDetails(FinancialPlannerRequest request) {
        boolean childDetails = request.children().stream()
                .anyMatch(child -> !isBlank(child.name()) || !isBlank(child.dob()));
        return !isBlank(request.get(MARITAL_STATUS))
                || !isBlank(request.get(SPOUSE_DOB))
                || nonZeroOrNonEmpty(request.get(SPOUSE_INCOME))
                || nonZeroOrNonEmpty(request.get(CHILDREN_COUNT))
                || nonZeroOrNonEmpty(request.get(DEPENDENTS))
                || childDetails;
    }

    private static void validateProfileChoices(FinancialPlannerRequest request, boolean instant)
            throws ValidationException {
        String marital = request.get(MARITAL_STATUS);
        if (!instant && !SINGLE.equals(marital) && !MARRIED.equals(marital)) {
            throw new ValidationException("marital_status must be single or married");
        }
        if (!Set.of("low", "medium", "high").contains(request.get(RISK_APPETITE))) {
            throw new ValidationException("risk_appetite must be one of: low, medium, high");
        }
        if (!Set.of("Beginner", "Intermediate", "Advance").contains(request.get(INVESTMENT_EXPERIENCE))) {
            throw new ValidationException("investment_experience must be one of: Beginner, Intermediate, Advance");
        }
    }

    private static void validateCashflowPresent(FinancialPlannerRequest request) throws ValidationException {
        if (isBlank(request.get(MONTHLY_INCOME)) || isBlank(request.get(MONTHLY_EXPENSES))
                || isBlank(request.get(MONTHLY_SAVINGS))) {
            throw new ValidationException("monthly_income, monthly_expenses, and monthly_savings are required");
        }
    }

    /** Spouse and children rules for single and married customers; returns the spouse's age (0 if single). */
    private static int validateMaritalDetails(FinancialPlannerRequest request, LocalDate today)
            throws ValidationException {
        if (SINGLE.equalsIgnoreCase(request.get(MARITAL_STATUS))) {
            if (!isBlank(request.get(SPOUSE_DOB)) || nonZeroOrNonEmpty(request.spouseAge())) {
                throw new ValidationException("spouse_dob must be empty when marital_status is single");
            }
            if (nonZeroOrNonEmpty(request.get(SPOUSE_INCOME))) {
                throw new ValidationException("spouse_income must be 0 when marital_status is single");
            }
            if (nonZeroOrNonEmpty(request.get(CHILDREN_COUNT))) {
                throw new ValidationException("children_count must be 0 when marital_status is single");
            }
            return 0;
        }

        if (isBlank(request.get(SPOUSE_DOB)) && isBlank(request.spouseAge())) {
            throw new ValidationException("spouse_dob is required when marital_status is married");
        }
        if (isBlank(request.get(SPOUSE_INCOME))) {
            throw new ValidationException("spouse_income is required when marital_status is married");
        }
        if (isBlank(request.get(CHILDREN_COUNT))) {
            throw new ValidationException("children_count is required when marital_status is married");
        }
        int spouseAge = spouseAge(request, today);
        if (spouseAge < MIN_ADULT_AGE || spouseAge > MAX_AGE) {
            throw new ValidationException("spouse age calculated from spouse_dob must be between 18 and 100 years");
        }
        OptionalLong childrenCount = NumberHelper.parseInt(trim(request.get(CHILDREN_COUNT)));
        if (childrenCount.isEmpty()) {
            throw new ValidationException("children_count must be a valid number");
        }
        if (childrenCount.getAsLong() < 0) {
            throw new ValidationException("children_count cannot be negative");
        }
        return spouseAge;
    }

    private static int spouseAge(FinancialPlannerRequest request, LocalDate today) throws ValidationException {
        String spouseDob = trim(request.get(SPOUSE_DOB));
        if (!spouseDob.isEmpty()) {
            LocalDate dob = DateHelper.parseDdMmYyyy(spouseDob)
                    .orElseThrow(() -> new ValidationException("spouse_dob must be in DD/MM/YYYY format"));
            if (dob.getYear() < MIN_YEAR || dob.isAfter(today)) {
                throw new ValidationException(
                        "spouse_dob year must be between 1900 and current year and cannot be a future date");
            }
            return DateHelper.ageOn(dob, today);
        }
        // Only reachable for requests built in code with a spouse age and no spouse_dob.
        OptionalLong age = NumberHelper.parseInt(trim(request.spouseAge()));
        if (age.isEmpty()) {
            throw new ValidationException("spouse_dob must be in DD/MM/YYYY format");
        }
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, age.getAsLong()));
    }

    private static void validateChildren(FinancialPlannerRequest request, boolean instant, int age, int spouseAge,
                                         LocalDate today) throws ValidationException {
        if (instant) {
            return;
        }
        String count = trim(request.get(CHILDREN_COUNT));
        boolean childDetails = request.children().stream()
                .anyMatch(child -> !isBlank(child.name()) || !isBlank(child.dob()));
        if ("0".equals(count) && childDetails) {
            throw new ValidationException("child details cannot be provided when children_count is 0");
        }
        if (count.isEmpty()) {
            return;
        }
        OptionalLong childrenCount = NumberHelper.parseInt(count);
        if (childrenCount.isEmpty()) {
            throw new ValidationException("children_count must be a valid number");
        }
        ChildRules.validate(request.children(), childrenCount.getAsLong(), age, request.get(MARITAL_STATUS),
                spouseAge, today);
    }

    private static void validateCashflowTotals(FinancialPlannerRequest request) throws ValidationException {
        double income = NumericRules.valueOrZero(request, MONTHLY_INCOME);
        double expenses = NumericRules.valueOrZero(request, MONTHLY_EXPENSES);
        double savings = NumericRules.valueOrZero(request, MONTHLY_SAVINGS);
        if (income > 0 && expenses > income) {
            throw new ValidationException("monthly_expenses cannot be greater than monthly_income");
        }
        if (income > 0 && savings > income) {
            throw new ValidationException("monthly_savings cannot be greater than monthly_income");
        }
        if (income > 0 && expenses + savings > income) {
            throw new ValidationException("monthly_expenses plus monthly_savings cannot be greater than monthly_income");
        }
    }

    private static boolean nonZeroOrNonEmpty(String value) {
        String trimmed = trim(value);
        return !trimmed.isEmpty() && !"0".equals(trimmed);
    }
}
