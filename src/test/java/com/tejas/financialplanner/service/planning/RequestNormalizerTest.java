package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.request.ChildDetail;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.GoalFlow;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import static com.tejas.financialplanner.service.planning.TestRequests.parse;
import static com.tejas.financialplanner.service.planning.TestRequests.validSingle;
import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RequestNormalizerTest {

    private final RequestNormalizer normalizer = new RequestNormalizer();

    @Test
    void trimsAndCanonicalisesFields() throws Exception {
        ObjectNode body = validSingle();
        body.put("goal_selection_mode", " Create-Your-Own ");
        body.put("full_name", "  Sample User ");
        body.put("email", " Sample.User@Example.COM ");
        body.put("marital_status", " SINGLE ");
        body.put("risk_appetite", " High ");
        body.put("investment_experience", "advanced");
        body.put("city", " Sample City ");
        body.set("selected_goals_json", com.tejas.financialplanner.service.planning.TestRequests.jsonValue(
                "[{\"key\":\" car_purchase \",\"label\":\" Car Purchase \",\"type\":\" SHORT \"}]"));

        FinancialPlannerRequest request = parse(body);
        normalizer.normalize(request);

        assertThat(request.get(RequestField.GOAL_SELECTION_MODE)).isEqualTo("create_your_own");
        assertThat(request.get(RequestField.FULL_NAME)).isEqualTo("Sample User");
        assertThat(request.get(RequestField.EMAIL)).isEqualTo("sample.user@example.com");
        assertThat(request.get(RequestField.MARITAL_STATUS)).isEqualTo("single");
        assertThat(request.get(RequestField.RISK_APPETITE)).isEqualTo("high");
        assertThat(request.get(RequestField.INVESTMENT_EXPERIENCE)).isEqualTo("Advance");
        assertThat(request.get(RequestField.CITY)).isEqualTo("Sample City");
        SelectedGoal goal = request.selectedGoals().get(0);
        assertThat(goal.key()).isEqualTo("car_purchase");
        assertThat(goal.label()).isEqualTo("Car Purchase");
        assertThat(goal.type()).isEqualTo("short");
    }

    @ParameterizedTest
    @CsvSource({"beginner,Beginner", "INTERMEDIATE,Intermediate", "advance,Advance", "' expert ',expert"})
    void canonicalisesInvestmentExperience(String input, String expected) throws Exception {
        ObjectNode body = validSingle();
        body.put("investment_experience", input);
        FinancialPlannerRequest request = parse(body);
        normalizer.normalize(request);
        assertThat(request.get(RequestField.INVESTMENT_EXPERIENCE)).isEqualTo(expected);
    }

    @Test
    void shortAndLongFlowsDefaultDependentsToZero() throws Exception {
        ObjectNode body = validSingle();
        body.remove("dependents");
        FinancialPlannerRequest request = parse(body);
        normalizer.normalize(request);
        assertThat(request.get(RequestField.DEPENDENTS)).isEqualTo("0");
    }

    @Test
    void explorerFlowLeavesDependentsEmpty() throws Exception {
        ObjectNode body = validSingle();
        body.remove("dependents");
        body.put("goal_selection_mode", "explorer");
        FinancialPlannerRequest request = parse(body);
        normalizer.normalize(request);
        assertThat(request.get(RequestField.DEPENDENTS)).isEmpty();
    }

    @Test
    void childAliasFillsOnlyMissingChildOneValues() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.CHILD_NAME, " Alias Name ");
        request.set(RequestField.CHILD_DOB, "01/01/2020");
        request.setChildren(List.of(new ChildDetail(2, "Two", "02/02/2021", 0),
                new ChildDetail(1, "", "05/05/2019", 0)));

        RequestNormalizer.mergeChildAliases(request);

        assertThat(request.children()).filteredOn(c -> c.index() == 1).singleElement().satisfies(child -> {
            assertThat(child.name()).isEqualTo("Alias Name");
            assertThat(child.dob()).isEqualTo("05/05/2019");
        });
    }

    @Test
    void childAliasAddsChildOneWhenAbsent() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.set(RequestField.CHILD_DOB, "01/01/2020");
        RequestNormalizer.mergeChildAliases(request);
        assertThat(request.children()).singleElement().satisfies(child -> {
            assertThat(child.index()).isEqualTo(1);
            assertThat(child.name()).isEmpty();
        });
    }

    @Test
    void noAliasLeavesChildrenUnchanged() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        RequestNormalizer.mergeChildAliases(request);
        assertThat(request.children()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"custom,create_your_own", "create your own,create_your_own", "create_your_own_goals,create_your_own",
            "Explorer,create_your_own", "INSTANT,instant", "weekly,weekly", "'',''"})
    void normalizesModes(String input, String expected) {
        assertThat(GoalFlow.normalizeMode(input)).isEqualTo(expected);
    }

    @Test
    void flowFollowsExplicitModeElseGoalTypes() {
        FinancialPlannerRequest request = new FinancialPlannerRequest();
        request.setSelectedGoals(List.of(goal("instant"), goal("long")));
        assertThat(GoalFlow.effectiveFlow(request)).isEqualTo(GoalFlow.EXPLORER);

        request.set(RequestField.GOAL_SELECTION_MODE, "instant");
        assertThat(GoalFlow.effectiveFlow(request)).isEqualTo(GoalFlow.INSTANT);
        request.set(RequestField.GOAL_SELECTION_MODE, "short");
        assertThat(GoalFlow.effectiveFlow(request)).isEqualTo(GoalFlow.SHORT);
        request.set(RequestField.GOAL_SELECTION_MODE, "long");
        assertThat(GoalFlow.effectiveFlow(request)).isEqualTo(GoalFlow.LONG);
        request.set(RequestField.GOAL_SELECTION_MODE, "custom");
        assertThat(GoalFlow.effectiveFlow(request)).isEqualTo(GoalFlow.EXPLORER);
    }

    @Test
    void detectFlowIgnoresUnknownTypes() {
        assertThat(GoalFlow.detectFlow(List.of())).isEmpty();
        assertThat(GoalFlow.detectFlow(List.of(goal("weekly")))).isEmpty();
        assertThat(GoalFlow.detectFlow(List.of(goal(" SHORT "), goal("weekly")))).isEqualTo("short");
    }

    private static SelectedGoal goal(String type) {
        return new SelectedGoal("k", "l", type, null, null, 1, 0, 0, null, false, false);
    }
}
