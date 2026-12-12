package com.tejas.financialplanner.mapper;

import static com.tejas.financialplanner.dto.request.RequestField.*;

import com.tejas.financialplanner.entity.FinancialPlannerReport;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.InsuranceType;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Copies request values into a new report row. */
public final class ReportRecords {

    private ReportRecords() {
    }

    public static FinancialPlannerReport fromRequest(long userId, FinancialPlannerRequest req) {
        FinancialPlannerReport report = new FinancialPlannerReport();
        report.setUserId(userId);
        report.setFullName(req.get(FULL_NAME));
        report.setContact(req.get(CONTACT));
        report.setEmail(req.get(EMAIL));
        report.setDob(req.get(DOB));
        report.setCity(req.get(CITY));
        report.setMaritalStatus(req.get(MARITAL_STATUS));
        report.setDependents((int) NumberHelper.parseIntOrZero(req.get(DEPENDENTS)));
        report.setChildrenCount((int) NumberHelper.parseIntOrZero(req.get(CHILDREN_COUNT)));
        report.setMonthlyIncome(money(req, MONTHLY_INCOME));
        report.setMonthlyExpenses(money(req, MONTHLY_EXPENSES));
        report.setMonthlySavings(money(req, MONTHLY_SAVINGS));
        report.setSpouseIncome(money(req, SPOUSE_INCOME));
        report.setSpouseAge(NumberHelper.parseIntOrZero(req.spouseAge()));
        report.setRiskAppetite(req.get(RISK_APPETITE));
        report.setInvestmentExperience(req.get(INVESTMENT_EXPERIENCE));
        report.setExistingLifeTerm(flag(req.insuranceFlag(InsuranceType.LIFE_TERM)));
        report.setExistingHealth(flag(req.insuranceFlag(InsuranceType.HEALTH)));
        report.setExistingCritical(flag(req.insuranceFlag(InsuranceType.CRITICAL)));
        report.setExistingPersonal(flag(req.insuranceFlag(InsuranceType.PERSONAL)));
        report.setExistingLifeTermCover(money(req, EXISTING_LIFE_TERM_COVER));
        report.setExistingHealthCover(money(req, EXISTING_HEALTH_COVER));
        report.setExistingCriticalCover(money(req, EXISTING_CRITICAL_COVER));
        report.setExistingPersonalCover(money(req, EXISTING_PERSONAL_COVER));
        report.setEducation1Inflation(money(req, EDUCATION_1_INFLATION));
        report.setEducation1LumpsumReturn(money(req, EDUCATION_1_LUMPSUM_RETURN));
        report.setEducation1SipReturn(money(req, EDUCATION_1_SIP_RETURN));
        report.setEducation1TargetAge(NumberHelper.parseIntOrZero(req.get(EDUCATION_1_TARGET_AGE)));
        report.setMarriage1Inflation(money(req, MARRIAGE_1_INFLATION));
        report.setMarriage1LumpsumReturn(money(req, MARRIAGE_1_LUMPSUM_RETURN));
        report.setMarriage1SipReturn(money(req, MARRIAGE_1_SIP_RETURN));
        report.setMarriage1TargetAge(NumberHelper.parseIntOrZero(req.get(MARRIAGE_1_TARGET_AGE)));
        report.setRetirementInflation(money(req, RETIREMENT_INFLATION));
        report.setRetirementPreReturn(money(req, RETIREMENT_PRE_RETURN));
        report.setRetirementPostReturn(money(req, RETIREMENT_POST_RETURN));
        report.setWealthInflation(money(req, WEALTH_INFLATION));
        report.setWealthLumpsumReturn(money(req, WEALTH_LUMPSUM_RETURN));
        report.setWealthSipReturn(money(req, WEALTH_SIP_RETURN));
        report.setGenericGoalInflation(money(req, GENERIC_GOAL_INFLATION));
        report.setGenericGoalLumpsumReturn(money(req, GENERIC_GOAL_LUMPSUM_RETURN));
        report.setGenericGoalSipReturn(money(req, GENERIC_GOAL_SIP_RETURN));
        report.setCalculationStatusCode(0);
        report.setGoalTypeEngine(false);
        return report;
    }

    private static BigDecimal money(FinancialPlannerRequest req, RequestField field) {
        return BigDecimal.valueOf(NumberHelper.parseOrZero(req.get(field)));
    }

    /** True for true, 1, yes or y (any case) after printing the value. */
    public static boolean flag(Object value) {
        String text;
        if (value instanceof Double d) {
            text = NumberHelper.formatDefault(d);
        } else {
            text = value == null ? "<nil>" : value.toString();
        }
        return switch (TextHelper.trim(text).toLowerCase(Locale.ROOT)) {
            case "true", "1", "yes", "y" -> true;
            default -> false;
        };
    }

    /** The goal as stored in JSON: empty optional fields are left out. */
    public static Map<String, Object> goalJson(SelectedGoal goal) {
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("key", goal.key());
        json.put("label", goal.label());
        json.put("type", goal.type());
        putIf(json, "categoryTitle", goal.categoryTitle(), !goal.categoryTitle().isEmpty());
        putIf(json, "timeline", goal.timeline(), !goal.timeline().isEmpty());
        json.put("amount", goal.amount());
        putIf(json, "years", goal.years(), goal.years() != 0);
        putIf(json, "months", goal.months(), goal.months() != 0);
        putIf(json, "customName", goal.customName(), !goal.customName().isEmpty());
        putIf(json, "retirement", true, goal.retirement());
        putIf(json, "annualBudget", true, goal.annualBudget());
        return json;
    }

    public static List<Map<String, Object>> goalsJson(List<SelectedGoal> goals) {
        return goals.stream().map(ReportRecords::goalJson).toList();
    }

    private static void putIf(Map<String, Object> json, String key, Object value, boolean present) {
        if (present) {
            json.put(key, value);
        }
    }
}
