package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.request.ChildDetail;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.InsuranceType;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.exception.RequestParseException;
import static com.tejas.financialplanner.service.planning.TestRequests.json;
import static com.tejas.financialplanner.service.planning.TestRequests.jsonValue;
import static com.tejas.financialplanner.service.planning.TestRequests.parse;
import static com.tejas.financialplanner.service.planning.TestRequests.validSingle;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RequestParserTest {

    private final RequestParser parser = new RequestParser(TestRequests.MAPPER, TestRequests.CLOCK);

    private FinancialPlannerRequest parseText(String body) throws RequestParseException {
        return parser.parse(body.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parsesTextNumericAndGoalFields() throws Exception {
        FinancialPlannerRequest request = parse(validSingle());

        assertThat(request.get(RequestField.FULL_NAME)).isEqualTo("Sample User");
        assertThat(request.get(RequestField.MONTHLY_INCOME)).isEqualTo("100000");
        assertThat(request.get(RequestField.SPOUSE_DOB)).isEmpty();
        assertThat(request.selectedGoals()).singleElement().satisfies(goal -> {
            assertThat(goal.key()).isEqualTo("car_purchase");
            assertThat(goal.years()).isEqualTo(3);
            assertThat(goal.amount()).isEqualTo(1000000);
        });
        assertThat(request.insuranceFlag(InsuranceType.HEALTH)).isEqualTo("no");
    }

    @Test
    void numericFieldsSentAsNumbersBecomeShortText() throws Exception {
        ObjectNode body = validSingle();
        body.put("monthly_income", 1000000);
        body.put("monthly_expenses", 40000.5);
        body.put("dependents", true);
        body.set("spouse_income", json("{\"a\":1}"));

        FinancialPlannerRequest request = parse(body);

        assertThat(request.get(RequestField.MONTHLY_INCOME)).isEqualTo("1e+06");
        assertThat(request.get(RequestField.MONTHLY_EXPENSES)).isEqualTo("40000.5");
        assertThat(request.get(RequestField.DEPENDENTS)).isEqualTo("true");
        assertThat(request.get(RequestField.SPOUSE_INCOME)).isEqualTo("{\"a\":1}");
    }

    @Test
    void nullFieldsAreTreatedAsMissing() throws Exception {
        ObjectNode body = validSingle();
        body.putNull("city");
        assertThat(parse(body).get(RequestField.CITY)).isEmpty();
    }

    @Test
    void nonStringTextFieldReportsAlphabeticallyFirstField() {
        ObjectNode body = validSingle();
        body.put("full_name", 5);
        body.put("contact", 9000000001L);
        assertThatThrownBy(() -> parse(body)).hasMessage("contact must be a string");
    }

    @Test
    void insuranceFlagsKeepTheirJsonType() throws Exception {
        ObjectNode body = validSingle();
        body.put("existing_life_term", true);
        body.put("existing_health", 1);
        body.set("existing_critical", json("{}"));
        body.putNull("existing_personal");

        FinancialPlannerRequest request = parse(body);

        assertThat(request.insuranceFlag(InsuranceType.LIFE_TERM)).isEqualTo(true);
        assertThat(request.insuranceFlag(InsuranceType.HEALTH)).isEqualTo(1.0);
        assertThat(request.insuranceFlag(InsuranceType.CRITICAL)).isSameAs(FinancialPlannerRequest.UNSUPPORTED_FLAG_VALUE);
        assertThat(request.insuranceFlag(InsuranceType.PERSONAL)).isNull();
        assertThat(FinancialPlannerRequest.UNSUPPORTED_FLAG_VALUE).hasToString("<unsupported>");
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"a":1,"a":2}                                             | duplicate JSON field "a" is not allowed
            {"selected_goals_json":[{"key":"x","key":"y"}]}           | duplicate JSON field "key" is not allowed
            [1,2]                                                     | request payload must be a JSON object
            {"full_name":"x"}                                         | selected_goals_json is required
            {"selected_goals_json":null}                              | selected_goals_json is required
            {bad json                                                 | Invalid financial planner request payload
            """)
    void rejectsMalformedPayloads(String body, String message) {
        assertThatThrownBy(() -> parseText(body)).isInstanceOf(RequestParseException.class).hasMessage(message);
    }

    @Test
    void rejectsEmptyBody() {
        assertThatThrownBy(() -> parseText("")).hasMessage("Invalid financial planner request payload");
    }

    @Test
    void sameKeyInSeparateObjectsIsAllowed() throws Exception {
        FinancialPlannerRequest request = parseText("""
                {"selected_goals_json":[{"key":"a"},{"key":"b"}]}""");
        assertThat(request.selectedGoals()).hasSize(2);
    }

    @Test
    void readsStringifiedGoalArray() throws Exception {
        ObjectNode body = validSingle();
        body.put("selected_goals_json", "[{\"key\":\"car_purchase\",\"years\":\"3\",\"months\":\"\"}]");
        FinancialPlannerRequest request = parse(body);
        assertThat(request.selectedGoals()).singleElement()
                .satisfies(goal -> assertThat(goal.years()).isEqualTo(3));
    }

    @Test
    void stringifiedNullMeansNoGoals() throws Exception {
        ObjectNode body = validSingle();
        body.put("selected_goals_json", "null");
        assertThat(parse(body).selectedGoals()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            "not json"                         | selected_goals_json must be a valid stringified JSON array: invalid JSON
            "{}"                               | selected_goals_json must be a valid stringified JSON array: expected an array of goal objects
            {"key":"x"}                        | selected_goals_json must be a JSON array or stringified JSON array: expected an array of goal objects
            5                                  | selected_goals_json must be a JSON array or stringified JSON array: expected an array of goal objects
            [5]                                | selected_goals_json must be a JSON array or stringified JSON array: each goal must be a JSON object
            [{"key":5}]                        | selected_goals_json must be a JSON array or stringified JSON array: key must be a string
            [{"timeline":3}]                   | selected_goals_json must be a JSON array or stringified JSON array: timeline must be a string
            [{"amount":"1000"}]                | selected_goals_json must be a JSON array or stringified JSON array: amount must be a number
            [{"retirement":"yes"}]             | selected_goals_json must be a JSON array or stringified JSON array: retirement must be true or false
            [{"years":"three"}]                | selected_goals_json must be a JSON array or stringified JSON array: years must be a whole number or an empty string
            [{"months":2.5}]                   | selected_goals_json must be a JSON array or stringified JSON array: months must be a whole number or an empty string
            [{"years":true}]                   | selected_goals_json must be a JSON array or stringified JSON array: years must be a whole number or an empty string
            [{"years":"99999999999"}]          | selected_goals_json must be a JSON array or stringified JSON array: years must be a whole number or an empty string
            """)
    void rejectsInvalidGoals(String goalsJson, String message) {
        ObjectNode body = validSingle();
        body.set("selected_goals_json", jsonValue(goalsJson));
        assertThatThrownBy(() -> parse(body)).hasMessage(message);
    }

    @Test
    void readsAllGoalFieldsAndToleratesNulls() throws Exception {
        ObjectNode body = validSingle();
        body.set("selected_goals_json", jsonValue("""
                [{"key":"others","label":"Others","type":"instant","categoryTitle":"Instant","timeline":"9 Months",
                  "amount":1500.5,"years":null,"months":" 9 ","customName":"Gift","retirement":true,
                  "annualBudget":false,"unknown":{"x":1}},
                 null,
                 {"key":null,"amount":null}]"""));

        FinancialPlannerRequest request = parse(body);

        assertThat(request.selectedGoals()).hasSize(3);
        SelectedGoal first = request.selectedGoals().get(0);
        assertThat(first.categoryTitle()).isEqualTo("Instant");
        assertThat(first.months()).isEqualTo(9);
        assertThat(first.years()).isZero();
        assertThat(first.customName()).isEqualTo("Gift");
        assertThat(first.retirement()).isTrue();
        assertThat(first.annualBudget()).isFalse();
        assertThat(request.selectedGoals().get(1).key()).isEmpty();
        assertThat(request.selectedGoals().get(2).amount()).isZero();
    }

    @Test
    void readsNumberedChildrenInIndexOrderAndDerivesAges() throws Exception {
        ObjectNode body = validSingle();
        body.put("child_2_name", " Child Two ");
        body.put("child_2_dob", "05/09/2020");
        body.put("child_1_name", "Child One");
        body.put("child_1_dob", "not a date");
        body.put("spouse_dob", "12/12/1990");

        FinancialPlannerRequest request = parse(body);

        assertThat(request.children()).extracting(ChildDetail::index).containsExactly(1, 2);
        assertThat(request.children().get(1).name()).isEqualTo("Child Two");
        assertThat(request.children().get(1).age()).isEqualTo(6);
        assertThat(request.children().get(0).age()).isZero();
        assertThat(request.spouseAge()).isEqualTo("36");
        assertThat(request.children().get(0).toString()).doesNotContain("Child One").contains("name=****");
    }

    @Test
    void legacyChildAliasesFillChildOne() throws Exception {
        ObjectNode body = validSingle();
        body.put("child_name", "Child One");
        body.put("child_dob", "10/06/2018");
        FinancialPlannerRequest request = parse(body);
        assertThat(request.children()).singleElement().satisfies(child -> {
            assertThat(child.index()).isEqualTo(1);
            assertThat(child.dob()).isEqualTo("10/06/2018");
        });
    }

    @Test
    void emptyAliasDoesNotConflictWithNumberedField() throws Exception {
        ObjectNode body = validSingle();
        body.put("child_name", "");
        body.putNull("child_dob");
        body.put("child_1_name", "Child One");
        assertThat(parse(body).children()).singleElement()
                .satisfies(child -> assertThat(child.name()).isEqualTo("Child One"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            {"child_name":"A","child_1_name":"B"}         | use either child_name or child_1_name, not both
            {"child_dob":"01/01/2020","child_1_dob":"02/02/2020"} | use either child_dob or child_1_dob, not both
            {"child_name":5}                              | child_name must be a string
            {"child_dob":5}                               | child_dob must be a string
            {"child_3_name":5}                            | child_3_name must be a string
            {"child_3_dob":[]}                            | child_3_dob must be a string in DD/MM/YYYY format
            """)
    void rejectsInvalidChildFields(String childFields, String message) {
        ObjectNode body = validSingle();
        json(childFields).properties().forEach(field -> body.set(field.getKey(), field.getValue()));
        assertThatThrownBy(() -> parse(body)).hasMessage(message);
    }

    @Test
    void childFieldsMustMatchThePattern() throws Exception {
        ObjectNode body = validSingle();
        body.put("child_0_name", "Zero");
        body.put("child_x_name", "X");
        body.put("child_99999999999_name", "Huge");
        FinancialPlannerRequest request = parse(body);
        assertThat(request.children()).extracting(ChildDetail::index).containsExactly(Integer.MAX_VALUE);
    }

    @Test
    void requestCopyIsIndependentAndToStringHidesValues() throws Exception {
        FinancialPlannerRequest request = parse(validSingle());
        FinancialPlannerRequest copy = request.copy();
        copy.set(RequestField.CITY, "Other City");
        copy.setInsuranceFlag(InsuranceType.HEALTH, null);
        copy.setSelectedGoals(null);
        copy.setChildren(null);
        copy.setSpouseAge(null);

        assertThat(request.get(RequestField.CITY)).isEqualTo("Sample City");
        assertThat(request.insuranceFlag(InsuranceType.HEALTH)).isEqualTo("no");
        assertThat(copy.selectedGoals()).isEmpty();
        assertThat(copy.children()).isEmpty();
        assertThat(copy.spouseAge()).isEmpty();
        assertThat(request.toString()).doesNotContain("Sample User").contains("goals=1");
        copy.set(RequestField.CITY, null);
        assertThat(copy.get(RequestField.CITY)).isEmpty();
    }
}
