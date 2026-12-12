package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.exception.PlanningException;
import static com.tejas.financialplanner.dto.request.RequestField.*;
import static com.tejas.financialplanner.util.NumberHelper.formatInr;
import static com.tejas.financialplanner.util.NumberHelper.parseOrZero;

import com.tejas.financialplanner.service.planning.PlanningMath.Assumptions;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalAssumptions;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalFeasibility;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalReport;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalSummary;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalTable;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.util.DateHelper;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.stereotype.Component;

/**
 * The Tejas planning engine: turns a normalized request into goal plans,
 * protection analysis, scores and recommendations.
 */
@Component
public class PlanningEngine {

    public static final String CALCULATION_ENGINE_VERSION = "1.0.0";
    public static final String ASSUMPTION_VERSION = "2026.01";
    public static final String RESPONSE_SCHEMA_VERSION = "tejas-json-v1";

    static final String ADVICE_FEASIBLE = "Congratulations! Your current monthly savings are sufficient to achieve "
            + "this goal within the selected timeline. Maintain your current savings plan to stay on track toward "
            + "your goal.";
    static final String ADVICE_GAP = "To achieve this goal within the fixed timeline, increase monthly investible "
            + "surplus by the funding gap amount. This assumes monthly expenses remain unchanged and the additional "
            + "income/surplus is invested toward this goal.";
    private static final List<String> COMMON_RECOMMENDATIONS = List.of(
            "If current savings are lower than the required SIP, either extend the timeline or increase monthly "
                    + "income/surplus as shown in the feasibility analysis.",
            "Review all goal values at least once every year and update them for inflation, income changes and "
                    + "family changes.",
            "Use annual step-up SIP whenever income increases instead of keeping the same contribution for many years.",
            "If any plan feels heavy on the current budget, you may review the Achievable Timeline, adjust it "
                    + "gradually, and continue the plan comfortably as your monthly surplus improves.",
            "Control non-essential expenses and redirect the saved amount toward your priority financial goals.",
            "Keep emergency fund and insurance protection separate from lifestyle purchases and long-term wealth goals.");

    private final Clock clock;

    public PlanningEngine(Clock clock) {
        this.clock = clock;
    }

    /** One goal's calculated figures. */
    private record GoalResult(GoalReport report, String roadmapLine, boolean feasible) {
    }

    public PlanningResponse calculate(FinancialPlannerRequest request) throws PlanningException {
        double income = parseOrZero(request.get(MONTHLY_INCOME));
        double expenses = parseOrZero(request.get(MONTHLY_EXPENSES));
        double savings = parseOrZero(request.get(MONTHLY_SAVINGS));
        if (income <= 0) {
            throw new PlanningException("FP_VALIDATION_001: monthly income must be greater than zero");
        }
        List<SelectedGoal> goals = request.selectedGoals();
        if (goals.isEmpty()) {
            throw new PlanningException("FP_GOAL_001: at least one goal is required");
        }

        List<GoalReport> reports = new ArrayList<>();
        List<String> roadmap = new ArrayList<>();
        int feasibleCount = 0;
        for (int i = 0; i < goals.size(); i++) {
            GoalResult result = calculateGoal(request, goals.get(i), i, expenses, savings);
            reports.add(result.report());
            roadmap.add(result.roadmapLine());
            if (result.feasible()) {
                feasibleCount++;
            }
        }

        double spouseIncome = parseOrZero(request.get(SPOUSE_INCOME));
        double familyIncome = income;
        if ("married".equalsIgnoreCase(TextHelper.trim(request.get(MARITAL_STATUS))) && spouseIncome > 0) {
            familyIncome += spouseIncome;
        }
        double investibleSurplus = Math.max(familyIncome - expenses, 0);

        ProtectionAnalysis.Insurance insurance = ProtectionAnalysis.insurance(request, familyIncome);
        int score = FinancialScore.calculate(request, income, expenses, savings, feasibleCount, goals.size(),
                insurance.totalGap());
        String status = FinancialScore.label(score);
        Map<String, Object> allocation = ProtectionAnalysis.assetAllocation(request.get(RISK_APPETITE));

        Map<String, Object> insuranceInvestment = new TreeMap<>();
        insuranceInvestment.put("interpretation",
                ProtectionAnalysis.familyInterpretation(request, familyIncome, investibleSurplus, insurance));
        insuranceInvestment.put(ProtectionAnalysis.GAP_SUMMARY, insurance.gapSummary());
        insuranceInvestment.put("insurance_gap_rows", insurance.rows());
        insuranceInvestment.put("investment_rows", ProtectionAnalysis.investmentRows(investibleSurplus, allocation));
        insuranceInvestment.put("asset_allocation", allocation);

        PlanningResponse.Data data = new PlanningResponse.Data(
                COMMON_RECOMMENDATIONS,
                "Action points based on your current financial position and selected goals",
                "Tejas Priority Recommendations",
                new TreeMap<>(Map.of("brand", "Tejas")),
                customer(request, income, expenses, savings),
                new PlanningResponse.DatabaseStatus(0, false, "", "",
                        "Calculated by Tejas Planning Engine; persistence follows API processing"),
                emailStatus(),
                DateTimeFormatter.ISO_INSTANT.format(Instant.now(clock).truncatedTo(ChronoUnit.SECONDS)),
                true,
                insuranceInvestment,
                new PlanningResponse.PdfStatus(false, "", ""),
                roadmap,
                "",
                "",
                reports,
                new PlanningResponse.Score(score, status),
                snapshot(income, expenses, savings, status, goals.size()));
        return new PlanningResponse(true, data,
                "Financial plan calculated successfully by Tejas Planning Engine", null);
    }

    private GoalResult calculateGoal(FinancialPlannerRequest request, SelectedGoal goal, int index,
                                     double expenses, double savings) throws PlanningException {
        if (goal.amount() <= 0) {
            throw new PlanningException(
                    "FP_GOAL_001: selected_goals_json[" + index + "].amount must be greater than zero");
        }
        Assumptions assumptions = PlanningMath.assumptionsFor(request, goal);
        int months = goal.years() * 12 + goal.months();
        if (months <= 0) {
            months = PlanningMath.defaultMonths(goal.type());
        }
        double years = months / 12.0;
        double future = goal.amount() * StrictMath.pow(1 + assumptions.inflation() / 100, years);
        double lump = future / StrictMath.pow(1 + assumptions.lumpReturn() / 100, years);
        double sip = PlanningMath.monthlySip(future, assumptions.sipReturn(), months);
        boolean feasible = savings >= sip;
        int achievableMonths = feasible ? months
                : PlanningMath.monthsToReach(future, assumptions.sipReturn(), savings);
        int extraMonths = Math.max(achievableMonths - months, 0);
        double requiredIncome = expenses + sip;

        String goalName = goalName(goal);
        String goalType = PlanningText.goalTypeLabel(goal.type());
        String timeline = PlanningText.goalTimeline(goal.type(), months);

        GoalReport report = new GoalReport(
                TextHelper.lowerTrim(goal.type()),
                goalName,
                PlanningText.priorityLabel(index),
                goalName,
                recommendations(feasible, goalType, assumptions),
                "Goal Summary",
                new GoalSummary(goalName, goalType, formatInr(goal.amount()), timeline, timeline),
                new GoalAssumptions(PlanningText.percentPerYear(assumptions.sipReturn()),
                        PlanningText.percentPerYear(assumptions.inflation()), "Goal based SIP planning"),
                new GoalFeasibility("Tejas Planning & Income Gap Analysis", feasible ? ADVICE_FEASIBLE : ADVICE_GAP,
                        PlanningText.achievable(achievableMonths, savings), formatInr(savings),
                        PlanningText.extraTime(extraMonths), formatInr(requiredIncome), timeline),
                List.of(new GoalTable(goalName, goalType, formatInr(future), formatInr(lump), formatInr(sip),
                        timeline)));
        String roadmapLine = goalName + ": target " + timeline + ", required monthly contribution " + formatInr(sip);
        return new GoalResult(report, roadmapLine, feasible);
    }

    /** Custom name, else label, else the key with underscores as spaces. */
    private static String goalName(SelectedGoal goal) {
        String name = TextHelper.trim(goal.customName());
        if (name.isEmpty()) {
            name = TextHelper.trim(goal.label());
        }
        return name.isEmpty() ? goal.key().replace('_', ' ') : name;
    }

    private static List<String> recommendations(boolean feasible, String goalType, Assumptions assumptions) {
        List<String> lines = new ArrayList<>();
        lines.add("Review the goal amount and " + NumberHelper.fixed(assumptions.inflation(), 2)
                + "% inflation assumption annually.");
        lines.add(feasible ? "Maintain the required contribution and review progress at least annually."
                : "Increase monthly surplus or extend the selected timeline.");
        if ("Instant Goal".equals(goalType)) {
            lines.add("Prefer low-volatility/liquid instruments because the goal horizon is short.");
        }
        return lines;
    }

    /** Customer block of the response. Contains personal data. */
    private Map<String, Object> customer(FinancialPlannerRequest request, double income, double expenses,
                                         double savings) {
        Map<String, Object> customer = new TreeMap<>();
        customer.put("name", request.get(FULL_NAME));
        customer.put("full_name", request.get(FULL_NAME));
        customer.put("contact", request.get(CONTACT));
        customer.put("email", request.get(EMAIL));
        customer.put("age", ageFromDob(request.get(DOB)));
        customer.put("city", request.get(CITY));
        customer.put("monthly_income", formatInr(income));
        customer.put("monthly_expenses", formatInr(expenses));
        customer.put("monthly_savings", formatInr(savings));
        return customer;
    }

    private int ageFromDob(String dob) {
        return DateHelper.parseDdMmYyyy(TextHelper.trim(dob))
                .map(date -> DateHelper.ageOn(date, LocalDate.now(clock)))
                .orElse(0);
    }

    private static Map<String, Object> emailStatus() {
        Map<String, Object> status = new TreeMap<>();
        status.put("sent", false);
        status.put("provider", "tejas_mailer");
        status.put("message", "Email delivery is handled after report persistence/PDF generation");
        return status;
    }

    private static Map<String, Object> snapshot(double income, double expenses, double savings, String status,
                                                int goalCount) {
        Map<String, Object> summary = new TreeMap<>();
        summary.put("title", "Customer Financial Snapshot");
        summary.put("points", List.of(
                "Total monthly income is " + formatInr(income) + ", giving this report its main cashflow base.",
                "Monthly expenses are " + formatInr(expenses) + " and monthly savings are " + formatInr(savings)
                        + ", and remaining funds are " + formatInr(Math.max(income - expenses - savings, 0)) + ".",
                "Current position is assessed as " + status + ".",
                goalCount + " selected goal(s) are calculated by the Tejas Planning Engine using the applicable "
                        + "goal assumptions.",
                "Savings ratio is " + NumberHelper.fixed(PlanningMath.ratio(savings, income), 1)
                        + "% and expense ratio is " + NumberHelper.fixed(PlanningMath.ratio(expenses, income), 1)
                        + "% of monthly income."));
        return summary;
    }
}
