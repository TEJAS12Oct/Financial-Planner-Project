package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import static com.tejas.financialplanner.service.planning.TestRequests.json;
import static com.tejas.financialplanner.service.planning.TestRequests.jsonValue;
import static com.tejas.financialplanner.service.planning.TestRequests.parseAndNormalize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.service.planning.TestRequests;
import com.tejas.financialplanner.dto.request.ChildDetail;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.RequestField;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Each case starts from a valid synthetic request, applies the changes in
 * {@code patch} (a JSON object; a null value removes the field) and expects
 * the given error message.
 */
class RequestValidatorTest {

    private final RequestValidator validator = new RequestValidator(TestRequests.CLOCK);

    private static ObjectNode patched(Supplier<ObjectNode> base, String patch) {
        ObjectNode body = base.get();
        json(patch).properties().forEach(field -> {
            if (field.getValue().isNull()) {
                body.remove(field.getKey());
            } else {
                body.set(field.getKey(), field.getValue());
            }
        });
        return body;
    }

    private void assertRejected(JsonNode body, String message) throws Exception {
        FinancialPlannerRequest request = parseAndNormalize(body);
        assertThatThrownBy(() -> validator.validate(request))
                .isInstanceOf(ValidationException.class)
                .hasMessage(message);
    }

    @Test
    void acceptsValidSingleMarriedAndInstantRequests() throws Exception {
        for (ObjectNode body : List.of(TestRequests.validSingle(), TestRequests.validMarried(),
                TestRequests.validInstant())) {
            FinancialPlannerRequest request = parseAndNormalize(body);
            assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();
        }
    }

    @Test
    void validationDoesNotChangeTheRequest() throws Exception {
        ObjectNode body = TestRequests.validSingle();
        body.remove("dependents");
        FinancialPlannerRequest request = TestRequests.parse(body);
        validator.validate(request);
        assertThat(request.get(RequestField.DEPENDENTS)).isEmpty();
    }

    @ParameterizedTest(name = "{2}")
    @CsvSource(delimiter = '|', textBlock = """
            {"selected_goals_json":[]}                                   | selected_goals_json must contain at least one goal
            {"goal_selection_mode":null}                                 | goal_selection_mode is required and must be one of: instant, short, long, create_your_own
            {"goal_selection_mode":"weekly"}                             | goal_selection_mode 'weekly' is invalid; supported values are: instant, short, long, create_your_own
            {"goal_selection_mode":"long"}                               | selected_goals_json[0].type 'short' is not allowed when goal_selection_mode is 'long'; only 'long' goals are allowed. Use goal_selection_mode 'create_your_own' to select multiple goal types
            {"full_name":"Al"}                                           | full_name must be between 3 and 100 characters
            {"full_name":"Sample User 2"}                                | full_name may contain only letters, spaces, apostrophes, dots, and hyphens
            {"full_name":"ÉÉ"}                                           | full_name may contain only letters, spaces, apostrophes, dots, and hyphens
            {"contact":"5000000001"}                                     | contact must be valid 10 digit Indian mobile number
            {"email":"not-an-email"}                                     | email must be valid
            {"email":"Name <a@b.com>"}                                   | email must be valid
            {"dob":"1990-03-15"}                                         | dob must be in DD/MM/YYYY format
            {"dob":"01/01/1899"}                                         | dob year must be between 1900 and current year and cannot be future date
            {"dob":"01/01/2027"}                                         | dob year must be between 1900 and current year and cannot be future date
            {"dob":"01/01/2010"}                                         | customer age calculated from dob must be between 18 and 100 years
            {"dob":"01/01/1920"}                                         | customer age calculated from dob must be between 18 and 100 years
            {"city":"  "}                                                | city is required
            {"city":"X"}                                                 | city must be between 2 and 100 characters
            {"children_count":null}                                      | children_count is required for short-term, long-term, and Explorer flows; 0 is allowed
            {"dependents":"two"}                                         | dependents must be a whole number
            {"marital_status":"divorced"}                                | marital_status must be single or married
            {"risk_appetite":"extreme"}                                  | risk_appetite must be one of: low, medium, high
            {"investment_experience":"expert"}                           | investment_experience must be one of: Beginner, Intermediate, Advance
            {"monthly_savings":null}                                     | monthly_income, monthly_expenses, and monthly_savings are required
            {"monthly_income":"100000.123"}                              | monthly_income can have maximum 2 decimal places
            {"monthly_income":"abc"}                                     | monthly_income must be numeric
            {"monthly_income":"NaN"}                                     | monthly_income must be numeric
            {"monthly_expenses":"-1"}                                    | monthly_expenses cannot be negative
            {"dependents":"1.5"}                                         | dependents must be a whole number
            {"monthly_income":"9999.99"}                                 | monthly_income must be at least 10000
            {"spouse_dob":"01/01/1990"}                                  | spouse_dob must be empty when marital_status is single
            {"spouse_income":"100"}                                      | spouse_income must be 0 when marital_status is single
            {"children_count":"1"}                                       | children_count must be 0 when marital_status is single
            {"child_1_name":"Child One"}                                 | child details cannot be provided when children_count is 0
            {"existing_health":"maybe"}                                  | existing_health must be one of: yes, no, true, false, 1, 0
            {"existing_health_cover":"abc"}                              | existing_health_cover must be numeric
            {"existing_health":null,"existing_health_cover":"500"}       | existing_health is required when existing_health_cover is greater than 0
            {"existing_health":"yes"}                                    | existing_health_cover must be greater than 0 when existing_health is selected
            {"existing_life_term_cover":"500"}                           | existing_life_term_cover must be 0 when existing_life_term is not selected
            {"education_1_inflation":"21"}                               | education_1_inflation must be between 0 and 20
            {"generic_goal_sip_return":"51"}                             | generic_goal_sip_return must be between 0 and 50
            {"marriage_1_target_age":"101"}                              | marriage_1_target_age must be between 1 and 100
            {"monthly_expenses":"100001"}                                | monthly_expenses cannot be greater than monthly_income
            {"monthly_expenses":"0","monthly_savings":"100001"}          | monthly_savings cannot be greater than monthly_income
            {"monthly_expenses":"70001"}                                 | monthly_expenses plus monthly_savings cannot be greater than monthly_income
            """)
    void rejectsSingleShortRequest(String patch, String message) throws Exception {
        assertRejected(patched(TestRequests::validSingle, patch), message);
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = '|', textBlock = """
            {"spouse_dob":null}                                          | spouse_dob is required when marital_status is married
            {"spouse_income":null}                                       | spouse_income is required when marital_status is married
            {"spouse_dob":"1991-08-20"}                                  | spouse_dob must be in DD/MM/YYYY format
            {"spouse_dob":"01/01/1800"}                                  | spouse_dob year must be between 1900 and current year and cannot be a future date
            {"spouse_dob":"01/01/2030"}                                  | spouse_dob year must be between 1900 and current year and cannot be a future date
            {"spouse_dob":"01/01/2012"}                                  | spouse age calculated from spouse_dob must be between 18 and 100 years
            {"children_count":"-1"}                                      | children_count cannot be negative
            {"children_count":"2"}                                       | children_count is 2 but 1 child detail(s) were provided; provide exactly one name and DOB for each child
            {"child_2_name":"Child Two"}                                 | child_2 details cannot be provided when children_count is 1
            {"child_1_dob":null}                                         | child_1_name and child_1_dob are both required when children_count is 1
            {"child_1_name":"Child 1"}                                   | child_1_name must be a valid name up to 100 characters
            {"child_1_dob":"2018-06-10"}                                 | child_1_dob must be in DD/MM/YYYY format
            {"child_1_dob":"01/01/2027"}                                 | child_1_dob cannot be a future date
            {"child_1_dob":"01/01/1995"}                                 | child age calculated from child_1_dob must be between 0 and 25 years
            {"dob":"15/03/2002"}                                         | child_1_dob is invalid; customer age must be at least 18 years greater than child age
            {"spouse_dob":"20/08/2002"}                                  | child_1_dob is invalid; spouse age must be at least 18 years greater than child age
            {"existing_health":"y","existing_health_cover":"500000","existing_life_term":1,"existing_life_term_cover":"0"} | existing_life_term_cover must be greater than 0 when existing_life_term is selected
            {"existing_critical":{}}                                     | existing_critical must be one of: yes, no, true, false, 1, 0
            {"existing_personal":2}                                      | existing_personal must be one of: yes, no, true, false, 1, 0
            {"retirement_inflation":"abc"}                               | retirement_inflation must be numeric
            {"selected_goals_json":[{"key":"retirement","label":"Retirement Planning","type":"long","timeline":"19 Years","amount":1,"years":19}]} | selected_goals_json[0].timeline must be between 20 and 25 Years for long goal key 'retirement'
            """)
    void rejectsMarriedLongRequest(String patch, String message) throws Exception {
        assertRejected(patched(TestRequests::validMarried, patch), message);
    }

    @ParameterizedTest(name = "{1}")
    @CsvSource(delimiter = '|', textBlock = """
            {"marital_status":"single"}                                  | Family details are not applicable for instant goals. marital_status and child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be empty or 0
            {"spouse_dob":"01/01/1990"}                                  | Family details are not applicable for instant goals. marital_status and child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be empty or 0
            {"spouse_income":"10"}                                       | Family details are not applicable for instant goals. marital_status and child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be empty or 0
            {"children_count":"1"}                                       | Family details are not applicable for instant goals. marital_status and child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be empty or 0
            {"dependents":"2"}                                           | Family details are not applicable for instant goals. marital_status and child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be empty or 0
            {"child_1_dob":"01/01/2020"}                                 | Family details are not applicable for instant goals. marital_status and child details must be empty; spouse_dob, spouse_income, children_count, and dependents must be empty or 0
            {"existing_health":"yes"}                                    | insurance details are not applicable for instant goals; insurance selections must be no/false/0 and cover amounts must be 0
            {"existing_health":"maybe"}                                  | insurance details are not applicable for instant goals; insurance selections must be no/false/0 and cover amounts must be 0
            {"existing_health_cover":"100"}                              | insurance details are not applicable for instant goals; insurance selections must be no/false/0 and cover amounts must be 0
            {"existing_health_cover":"abc"}                              | existing_health_cover must be numeric
            """)
    void rejectsInstantRequest(String patch, String message) throws Exception {
        assertRejected(patched(TestRequests::validInstant, patch), message);
    }

    @Test
    void instantAllowsZeroFamilyValuesAndExplicitNoInsurance() throws Exception {
        ObjectNode body = patched(TestRequests::validInstant, """
                {"spouse_income":"0","children_count":"0","dependents":"0","existing_health":"no",
                 "existing_life_term":false,"existing_health_cover":"0"}""");
        FinancialPlannerRequest request = parseAndNormalize(body);
        assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();
    }

    @Test
    void explorerRequiresDependents() throws Exception {
        assertRejected(patched(TestRequests::validSingle, "{\"goal_selection_mode\":\"create_your_own\",\"dependents\":null}"),
                "dependents is required when selected goals contain multiple goal types (Explorer flow)");
    }

    @Test
    void explorerAcceptsMixedGoalTypes() throws Exception {
        ObjectNode body = patched(TestRequests::validSingle, "{\"goal_selection_mode\":\"create_your_own\"}");
        body.set("selected_goals_json", jsonValue("""
                [{"key":"iphone","label":"Phone","type":"instant","timeline":"6 Months","amount":50000,"months":6},
                 {"key":"wealth","label":"Wealth Creation","type":"long","timeline":"within 20 years","amount":5000000,"years":20},
                 {"key":"others","label":"Others","type":"instant","timeline":"12 Months","amount":5000,"months":12,"customName":"Gift"}]"""));
        FinancialPlannerRequest request = parseAndNormalize(body);
        assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();
    }

    @Test
    void spouseAgeFromCodeIsUsedWhenNoSpouseDob() throws Exception {
        FinancialPlannerRequest request = parseAndNormalize(patched(TestRequests::validMarried,
                "{\"spouse_dob\":null}"));
        request.setSpouseAge("40");
        assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();

        request.setSpouseAge("forty");
        assertThatThrownBy(() -> validator.validate(request)).hasMessage("spouse_dob must be in DD/MM/YYYY format");
    }

    @Test
    void childAliasFromCodeIsValidated() throws Exception {
        FinancialPlannerRequest request = parseAndNormalize(patched(TestRequests::validMarried,
                "{\"child_1_name\":null,\"child_1_dob\":null}"));
        request.set(RequestField.CHILD_NAME, "Child One");
        request.set(RequestField.CHILD_DOB, "10/06/2018");
        assertThatCode(() -> validator.validate(request)).doesNotThrowAnyException();
    }

    @Test
    void duplicateChildIndexIsRejected() throws Exception {
        FinancialPlannerRequest request = parseAndNormalize(patched(TestRequests::validMarried,
                "{\"children_count\":\"2\"}"));
        request.setChildren(List.of(new ChildDetail(1, "Child One", "10/06/2018", 0),
                new ChildDetail(1, "Child Again", "10/06/2019", 0)));
        assertThatThrownBy(() -> validator.validate(request)).hasMessage("child_1 details are duplicated");
    }

    @Test
    void invalidChildrenCountTextIsRejected() throws Exception {
        FinancialPlannerRequest request = parseAndNormalize(TestRequests.validMarried());
        request.set(RequestField.CHILDREN_COUNT, "x");
        // The numeric-format rule reports it first.
        assertThatThrownBy(() -> validator.validate(request)).hasMessage("children_count must be numeric");
    }

    @Test
    void targetAgeZeroOrEmptyIsSkippedButFractionRejected() throws Exception {
        FinancialPlannerRequest ok = parseAndNormalize(patched(TestRequests::validSingle,
                "{\"education_1_target_age\":\"0\",\"marriage_1_target_age\":\"\"}"));
        assertThatCode(() -> validator.validate(ok)).doesNotThrowAnyException();

        FinancialPlannerRequest request = parseAndNormalize(TestRequests.validSingle());
        request.set(RequestField.EDUCATION_1_TARGET_AGE, "18.5");
        assertThatThrownBy(() -> validator.validate(request)).hasMessage("education_1_target_age must be a whole number");
    }
}
