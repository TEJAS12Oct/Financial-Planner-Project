package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.exception.PlanningException;
import static com.tejas.financialplanner.service.planning.TestRequests.jsonValue;
import static com.tejas.financialplanner.service.planning.TestRequests.parseAndNormalize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PlanningEngineTest {

    private final PlanningEngine engine = new PlanningEngine(TestRequests.CLOCK);

    private static SelectedGoal goal(String key, String type, double amount, int years, int months) {
        return new SelectedGoal(key, "", type, "", "", amount, years, months, "", false, false);
    }

    // ---- maths ----

    @Test
    void sipWithZeroReturnIsSimpleDivision() {
        assertThat(PlanningMath.monthlySip(1200, 0, 12)).isEqualTo(100);
        assertThat(PlanningMath.monthsToReach(1200, 0, 100)).isEqualTo(12);
        assertThat(PlanningMath.monthsToReach(1250, 0, 100)).isEqualTo(13);
    }

    @Test
    void sipIsAnnuityDue() {
        // 12% p.a. over 12 months: factor = ((1.01^12 - 1) / 0.01) * 1.01 ≈ 12.8093
        assertThat(PlanningMath.monthlySip(128093, 12, 12)).isCloseTo(10000, within(1.0));
        assertThat(PlanningMath.monthsToReach(128093, 12, 10000)).isEqualTo(12);
    }

    @Test
    void sipAndMonthsReturnZeroForNonPositiveInputs() {
        assertThat(PlanningMath.monthlySip(0, 12, 12)).isZero();
        assertThat(PlanningMath.monthlySip(100, 12, 0)).isZero();
        assertThat(PlanningMath.monthlySip(100, -1200, 12)).isZero();
        assertThat(PlanningMath.monthlySip(Double.MAX_VALUE, 1e9, 1000)).isZero();
        assertThat(PlanningMath.monthsToReach(100, 12, 0)).isZero();
        assertThat(PlanningMath.monthsToReach(0, 12, 10)).isZero();
        assertThat(PlanningMath.monthsToReach(1e9, -600, 10)).isZero();
        assertThat(PlanningMath.monthsToReach(1e300, 1e-300, 1e-300)).isZero();
    }

    @Test
    void ratioIsZeroWithoutABase() {
        assertThat(PlanningMath.ratio(10, 0)).isZero();
        assertThat(PlanningMath.ratio(25, 100)).isEqualTo(25);
    }

    @ParameterizedTest
    @CsvSource({"instant,12", "long,300", "long-term,300", "long_term,300", "short,36", "'',36"})
    void defaultMonthsByType(String type, int months) {
        assertThat(PlanningMath.defaultMonths(type)).isEqualTo(months);
    }

    @Test
    void retirementAndWealthUseRequestAssumptionsWhenPositive() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.RETIREMENT_INFLATION, "7");
        request.set(RequestField.RETIREMENT_PRE_RETURN, "13");
        request.set(RequestField.WEALTH_INFLATION, "0");
        request.set(RequestField.WEALTH_SIP_RETURN, "14");
        request.set(RequestField.WEALTH_LUMPSUM_RETURN, "abc");

        assertThat(PlanningMath.assumptionsFor(request, goal("retirement", "long", 1, 0, 0)))
                .isEqualTo(new PlanningMath.Assumptions(7, 13, 13));
        assertThat(PlanningMath.assumptionsFor(request, goal("wealth", "long_term", 1, 0, 0)))
                .isEqualTo(new PlanningMath.Assumptions(6, 14, 12));
        assertThat(PlanningMath.assumptionsFor(request, goal("iphone", "instant", 1, 0, 0)))
                .isEqualTo(new PlanningMath.Assumptions(6, 10, 10));
        assertThat(PlanningMath.assumptionsFor(request, goal("car_purchase", "short", 1, 0, 0)))
                .isEqualTo(new PlanningMath.Assumptions(6, 11, 11));
    }

    // ---- wording ----

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            instant | 1  | 1 Month
            instant | 9  | 9 Months
            short   | 12 | 1 Year
            short   | 36 | 3 Years
            long    | 30 | 2.5 Years
            long    | 13 | 1.1 Years
            short   | 0  | -
            """)
    void goalTimeline(String type, int months, String expected) {
        assertThat(PlanningText.goalTimeline(type, months)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            0  | -
            1  | 1 Month
            5  | 5 Months
            12 | 1 Year
            24 | 2 Years
            14 | 1 Years 2 Months
            """)
    void duration(int months, String expected) {
        assertThat(PlanningText.duration(months)).isEqualTo(expected);
    }

    @Test
    void otherLabels() {
        assertThat(PlanningText.achievable(10, 0)).isEqualTo("Not achievable with current savings");
        assertThat(PlanningText.achievable(10, 1)).isEqualTo("10 Months");
        assertThat(PlanningText.extraTime(0)).isEqualTo("No extra time required");
        assertThat(PlanningText.extraTime(2)).isEqualTo("2 Months");
        assertThat(PlanningText.priorityLabel(0)).isEqualTo("High");
        assertThat(PlanningText.priorityLabel(2)).isEqualTo("Medium");
        assertThat(PlanningText.priorityLabel(3)).isEqualTo("Normal");
        assertThat(PlanningText.percentPerYear(12)).isEqualTo("12% p.a.");
        assertThat(PlanningText.percentPerYear(7.5)).isEqualTo("7.50% p.a.");
        assertThat(PlanningText.goalTypeLabel("LONG")).isEqualTo("Long-Term Goal");
        assertThat(PlanningText.goalTypeLabel("instant")).isEqualTo("Instant Goal");
        assertThat(PlanningText.goalTypeLabel("weekly")).isEqualTo("Short-Term Goal");
    }

    // ---- score ----

    @ParameterizedTest
    @CsvSource({"100,High", "75,High", "74,Average", "50,Average", "49,Low", "0,Low"})
    void scoreLabel(int score, String label) {
        assertThat(FinancialScore.label(score)).isEqualTo(label);
    }

    @Test
    void scoreBands() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.INVESTMENT_EXPERIENCE, "Advanced");
        // 25 + 15 + 15 + 20 + 15 + 10 = 100 (capped)
        assertThat(FinancialScore.calculate(request, 100, 10, 40, 1, 1, 0)).isEqualTo(100);

        request.set(RequestField.INVESTMENT_EXPERIENCE, null);
        // savings 5% -> 7, expenses 90% -> 5, reserve 0, gap with no cover -> 4, no goals, beginner 5
        assertThat(FinancialScore.calculate(request, 100, 90, 0, 0, 0, 1)).isEqualTo(21);

        request.set(RequestField.EXISTING_HEALTH_COVER, "1");
        request.set(RequestField.INVESTMENT_EXPERIENCE, "intermediate");
        // savings 15% -> 14, expenses 60% -> 10, reserve 8, cover 10, half goals 7.5, 8 => 57.5 -> 58
        assertThat(FinancialScore.calculate(request, 100, 60, 15, 1, 2, 1)).isEqualTo(58);
        // savings 20% -> 20
        assertThat(FinancialScore.calculate(request, 100, 60, 20, 1, 2, 1)).isEqualTo(64);
        // zero income: ratios 0 -> 7 and 15
        assertThat(FinancialScore.calculate(request, 0, 60, 20, 0, 1, 1)).isEqualTo(48);
    }

    // ---- protection ----

    @Test
    void insuranceGapUsesRecommendedMinimums() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.DEPENDENTS, "2");
        request.set(RequestField.EXISTING_HEALTH_COVER, "600000");

        ProtectionAnalysis.Insurance insurance = ProtectionAnalysis.insurance(request, 10000);

        // annual 120000: life 1440000, health 500000, critical 500000, accident 1000000
        assertThat(insurance.rows()).extracting(row -> row.get("Recommended Cover"))
                .containsExactly("₹14,40,000", "₹5,00,000", "₹5,00,000", "₹10,00,000");
        assertThat(insurance.rows().get(1)).containsEntry("Gap Status", "Adequate")
                .containsEntry("Protection Gap", "₹0");
        assertThat(insurance.totalGap()).isEqualTo(3440000 - 600000);
        assertThat(insurance.gapSummary()).containsEntry("Gap Status", "Action Required");
    }

    /** "gap_value" must be 2840000; a plain double would give 2840000.0, and larger gaps 1.98E7. */
    @Test
    void gapValueIsWrittenAsAWholeNumber() throws Exception {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.DEPENDENTS, "2");
        request.set(RequestField.EXISTING_HEALTH_COVER, "600000");
        Map<String, Object> small = ProtectionAnalysis.insurance(request, 10000).gapSummary();
        Map<String, Object> large = ProtectionAnalysis.insurance(new FinancialPlannerRequest(), 100000).gapSummary();
        Map<String, Object> none = ProtectionAnalysis.insurance(fullyCovered(), 10000).gapSummary();

        ObjectMapper mapper = new ObjectMapper();
        assertThat(mapper.writeValueAsString(small)).contains("\"gap_value\":2840000");
        assertThat(mapper.writeValueAsString(large)).contains("\"gap_value\":19800000");
        assertThat(mapper.writeValueAsString(none)).contains("\"gap_value\":0");
    }

    private static FinancialPlannerRequest fullyCovered() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        for (RequestField field : List.of(RequestField.EXISTING_LIFE_TERM_COVER, RequestField.EXISTING_HEALTH_COVER,
                RequestField.EXISTING_CRITICAL_COVER, RequestField.EXISTING_PERSONAL_COVER)) {
            request.set(field, "100000000");
        }
        return request;
    }

    @Test
    void fullCoverMeansNoGap() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        for (RequestField field : List.of(RequestField.EXISTING_LIFE_TERM_COVER, RequestField.EXISTING_HEALTH_COVER,
                RequestField.EXISTING_CRITICAL_COVER, RequestField.EXISTING_PERSONAL_COVER)) {
            request.set(field, "100000000");
        }
        ProtectionAnalysis.Insurance insurance = ProtectionAnalysis.insurance(request, 10000);
        assertThat(insurance.totalGap()).isZero();
        assertThat(insurance.gapSummary()).containsEntry("Gap Status", "Adequate");
    }

    @Test
    void assetAllocationByRisk() {
        assertThat(ProtectionAnalysis.assetAllocation(" LOW ")).containsEntry("Equity", "30%").containsEntry("Debt", "60%");
        assertThat(ProtectionAnalysis.assetAllocation("high")).containsEntry("Equity", "75%");
        assertThat(ProtectionAnalysis.assetAllocation(null)).containsEntry("Equity", "60%")
                .containsEntry("Gold / Alternatives", "10%");
    }

    @Test
    void investmentRowsFallBackToDashForMissingAllocation() {
        List<Map<String, Object>> rows = ProtectionAnalysis.investmentRows(1000, Map.of());
        assertThat(rows.get(2)).containsEntry("Suggested Product Type", "- Equity, - Debt, - Gold")
                .containsEntry("Monthly Allocation", "₹300");
    }

    @Test
    void familyInterpretationDescribesHousehold() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.MARITAL_STATUS, "Married");
        request.set(RequestField.CHILDREN_COUNT, "2");
        request.set(RequestField.DEPENDENTS, "1");
        request.set(RequestField.SPOUSE_INCOME, "20000");
        request.set(RequestField.RISK_APPETITE, "hIGH");
        request.setSpouseAge("35");
        ProtectionAnalysis.Insurance insurance = ProtectionAnalysis.insurance(request, 50000);

        List<String> lines = ProtectionAnalysis.familyInterpretation(request, 50000, 10000, insurance);

        assertThat(lines).contains(
                "Family definition considered: Self + Spouse + 2 Child/Children + 1 Dependent(s).",
                "Total members considered for protection planning: 5.",
                "Asset allocation is based on selected risk appetite: High.",
                "Spouse age considered: 35 years.",
                "Spouse monthly income considered: ₹20,000.");
    }

    @Test
    void familyInterpretationForSingleWithoutRisk() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        ProtectionAnalysis.Insurance insurance = ProtectionAnalysis.insurance(request, 50000);
        List<String> lines = ProtectionAnalysis.familyInterpretation(request, 50000, 0, insurance);
        assertThat(lines).hasSize(8)
                .contains("Family definition considered: Self.",
                        "Asset allocation is based on selected risk appetite: Not specified.");
    }

    @Test
    void marriedWithoutSpouseAgeSkipsAgeLine() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.MARITAL_STATUS, "married");
        ProtectionAnalysis.Insurance insurance = ProtectionAnalysis.insurance(request, 50000);
        assertThat(ProtectionAnalysis.familyInterpretation(request, 50000, 0, insurance))
                .hasSize(9).noneMatch(line -> line.startsWith("Spouse age"));
    }

    // ---- engine ----

    @Test
    void rejectsZeroIncomeAndMissingGoals() throws Exception {
        FinancialPlannerRequest request = parseAndNormalize(TestRequests.validSingle());
        request.set(RequestField.MONTHLY_INCOME, "0");
        assertThatThrownBy(() -> engine.calculate(request))
                .isInstanceOf(PlanningException.class)
                .hasMessage("FP_VALIDATION_001: monthly income must be greater than zero");

        request.set(RequestField.MONTHLY_INCOME, "100000");
        request.setSelectedGoals(List.of());
        assertThatThrownBy(() -> engine.calculate(request)).hasMessage("FP_GOAL_001: at least one goal is required");

        request.setSelectedGoals(List.of(goal("car_purchase", "short", 1, 3, 0), goal("x", "short", 0, 1, 0)));
        assertThatThrownBy(() -> engine.calculate(request))
                .hasMessage("FP_GOAL_001: selected_goals_json[1].amount must be greater than zero");
    }

    @Test
    void namesGoalsAndUsesDefaultDurationWhenMissing() throws Exception {
        ObjectNode body = TestRequests.validSingle();
        body.put("monthly_savings", "0");
        body.put("dob", "bad");
        body.set("selected_goals_json", jsonValue("""
                [{"key":"own_marriage","type":"short","amount":100000},
                 {"key":"x","label":" Labelled ","type":"instant","amount":1000,"months":6,"customName":" Custom "}]"""));
        FinancialPlannerRequest request = parseAndNormalize(body);

        PlanningResponse response = engine.calculate(request);

        PlanningResponse.GoalReport first = response.data().reports().get(0);
        assertThat(first.title()).isEqualTo("own marriage");
        assertThat(first.summary().timeline()).isEqualTo("3 Years");
        assertThat(first.feasibility().achievableTimelineWithSavings()).isEqualTo("Not achievable with current savings");
        assertThat(first.recommendations()).hasSize(2);
        PlanningResponse.GoalReport second = response.data().reports().get(1);
        assertThat(second.title()).isEqualTo("Custom");
        assertThat(second.recommendations()).hasSize(3);
        assertThat(response.data().customer()).containsEntry("age", 0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void spouseIncomeCountsOnlyWhenMarried() throws Exception {
        FinancialPlannerRequest married = parseAndNormalize(TestRequests.validMarried());
        Map<String, Object> marriedInsurance = engine.calculate(married).data().insuranceInvestment();
        assertThat((List<Object>) marriedInsurance.get("interpretation"))
                .contains("Total family monthly income considered: ₹1,50,000.");

        FinancialPlannerRequest single = parseAndNormalize(TestRequests.validSingle());
        single.set(RequestField.SPOUSE_INCOME, "50000");
        Map<String, Object> singleInsurance = engine.calculate(single).data().insuranceInvestment();
        assertThat((List<Object>) singleInsurance.get("interpretation"))
                .contains("Total family monthly income considered: ₹1,00,000.");
    }

    @Test
    void generatedAtComesFromTheClock() throws Exception {
        PlanningResponse response = engine.calculate(parseAndNormalize(TestRequests.validSingle()));
        assertThat(response.data().generatedAt()).isEqualTo("2026-12-12T06:30:00Z");
        assertThat(response.success()).isTrue();
    }
}
