package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.dto.request.SelectedGoal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GoalRulesTest {

    private static SelectedGoal goal(String key, String label, String type, String timeline, double amount,
                                     int years, int months, String customName) {
        return new SelectedGoal(key, label, type, "", timeline, amount, years, months, customName, false, false);
    }

    @Test
    void acceptsEachGoalTypeAtItsLimits() {
        assertThatCode(() -> GoalRules.validateSelectedGoals(List.of(
                goal("iphone", "Phone", "instant", "6 Months", 1, 0, 6, ""),
                goal("TV", "TV", "instant", " 12 months ", 1, 0, 12, ""),
                goal("car_purchase", "Car Purchase", "short", "1 Year", 1, 1, 0, ""),
                goal("home_purchase", "Home Purchase / Home Upgrade", "short", "5 years", 1, 5, 0, ""),
                goal("retirement", "Retirement Planning", "long", "Within 25 Years", 1, 25, 0, ""))))
                .doesNotThrowAnyException();
    }

    @Test
    void emptyGoalListIsRejected() {
        assertThatThrownBy(() -> GoalRules.validateSelectedGoals(List.of()))
                .hasMessage("selected_goals_json must contain at least one goal");
    }

    @ParameterizedTest(name = "{8}")
    @CsvSource(delimiter = '|', nullValues = "NULL", textBlock = """
            iphone       | Phone        | ''       | 6 Months  | 1 | 0 | 6  | '' | selected_goals_json[0].type is required
            iphone       | Phone        | weekly   | 6 Months  | 1 | 0 | 6  | '' | selected_goals_json[0].type 'weekly' is invalid; supported types are: instant, short, long
            ''           | Phone        | instant  | 6 Months  | 1 | 0 | 6  | '' | selected_goals_json[0].key is required for type 'instant'
            laptop       | Laptop       | instant  | 6 Months  | 1 | 0 | 6  | '' | selected_goals_json[0].key 'laptop' is invalid for type 'instant'; supported instant goal keys are: bike, fridge, iphone, others, playstation, tv, vacation, washing_machine
            car_purchase | Car Purchase | long     | 3 Years   | 1 | 3 | 0  | '' | selected_goals_json[0].key 'car_purchase' is invalid for type 'long'; the goal 'car_purchase' belongs to type 'short'. Select type 'short'. Supported long goal keys are: retirement, wealth
            iphone       | ''           | instant  | 6 Months  | 1 | 0 | 6  | '' | selected_goals_json[0].label is required for instant goal key 'iphone'
            iphone       | Mobile       | instant  | 6 Months  | 1 | 0 | 6  | '' | selected_goals_json[0].label 'Mobile' is invalid for instant goal key 'iphone'; expected label is 'Phone'
            iphone       | Phone        | instant  | 6 Months  | 0 | 0 | 6  | '' | selected_goals_json[0].amount must be greater than 0
            iphone       | Phone        | instant  | ''        | 1 | 0 | 6  | '' | selected_goals_json[0].timeline is required for instant goal key 'iphone'
            iphone       | Phone        | instant  | six months| 1 | 0 | 6  | '' | selected_goals_json[0].timeline must be in month format, for example '12 Months', for instant goal key 'iphone'
            car_purchase | Car Purchase | short    | 3 Yrs     | 1 | 3 | 0  | '' | selected_goals_json[0].timeline must be in year format, for example '1 Years', for short goal key 'car_purchase'
            iphone       | Phone        | instant  | 1 Year    | 1 | 0 | 6  | '' | selected_goals_json[0].timeline must use Months for instant goal key 'iphone'
            iphone       | Phone        | instant  | 13 Months | 1 | 0 | 13 | '' | selected_goals_json[0].timeline must be between 6 and 12 Months for instant goal key 'iphone'
            iphone       | Phone        | instant  | 9 Months  | 1 | 0 | 8  | '' | selected_goals_json[0].timeline '9 Months' does not match months=8 for instant goal key 'iphone'
            iphone       | Phone        | instant  | 99999999999999999999 Months | 1 | 0 | 6 | '' | selected_goals_json[0].timeline contains an invalid numeric value
            car_purchase | Car Purchase | short    | 36 Months | 1 | 3 | 0  | '' | selected_goals_json[0].timeline must use Years for short goal key 'car_purchase'
            car_purchase | Car Purchase | short    | 6 Years   | 1 | 6 | 0  | '' | selected_goals_json[0].timeline must be between 1 and 5 Years for short goal key 'car_purchase'
            car_purchase | Car Purchase | short    | 3 Years   | 1 | 4 | 0  | '' | selected_goals_json[0].timeline '3 Years' does not match years=4 for short goal key 'car_purchase'
            iphone       | Phone        | instant  | 6 Months  | 1 | 1 | 6  | '' | selected_goals_json[0].years must not be provided for instant goal key 'iphone'
            car_purchase | Car Purchase | short    | 3 Years   | 1 | 3 | 2  | '' | selected_goals_json[0].months must not be provided for short goal key 'car_purchase'
            others       | Others       | instant  | 6 Months  | 1 | 0 | 6  | ' '| selected_goals_json[0].customName is required for instant goal key 'others'
            """)
    void rejectsInvalidGoal(String key, String label, String type, String timeline, double amount, int years,
                            int months, String customName, String message) {
        assertThatThrownBy(() -> GoalRules.validateSelectedGoals(
                List.of(goal(key, label, type, timeline, amount, years, months, customName))))
                .isInstanceOf(ValidationException.class)
                .hasMessage(message);
    }

    @Test
    void durationRulesApplyEvenWhenTimelineMatches() {
        // A timeline/years mismatch is caught first, so check the duration rules directly
        // with a goal whose timeline is consistent but whose numeric fields break the limits.
        SelectedGoal goal = goal("wealth", "Wealth Creation", "long", "20 Years", 1, 20, 3, "");
        assertThatThrownBy(() -> GoalRules.validateSelectedGoals(List.of(goal)))
                .hasMessage("selected_goals_json[0].months must not be provided for long goal key 'wealth'");
    }

    @Test
    void duplicateKeysAreRejectedCaseInsensitively() {
        assertThatThrownBy(() -> GoalRules.validateSelectedGoals(List.of(
                goal("iphone", "Phone", "instant", "6 Months", 1, 0, 6, ""),
                goal("IPHONE", "Phone", "instant", "6 Months", 1, 0, 6, ""))))
                .hasMessage("selected_goals_json[1].key 'iphone' must be unique");
    }

    @Test
    void catalogLookupsIgnoreCaseAndSpacing() {
        assertThat(GoalCatalog.find(" Retirement ")).isPresent();
        assertThat(GoalCatalog.find("unknown")).isEmpty();
        assertThat(GoalCatalog.keysOfType(" SHORT "))
                .containsExactly("car_purchase", "higher_education", "home_purchase", "own_marriage");
        assertThat(GoalCatalog.keysOfType("weekly")).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"a@b,true", "a.b@example.com,true", "a+tag@example.co.in,true", "a..b@c.com,false",
            "a b@c.com,false", "Name <a@b.com>,false", "'\"a b\"@c.com',false", "a@[1.2.3.4],false",
            "a@b.c.,false", "@b.com,false", "a@,false"})
    void emailRules(String email, boolean valid) {
        assertThat(EmailAddresses.isValid(email)).isEqualTo(valid);
    }

    @Test
    void emailRejectsNullAndOverlongAddresses() {
        assertThat(EmailAddresses.isValid(null)).isFalse();
        assertThat(EmailAddresses.isValid("a".repeat(250) + "@b.com")).isFalse();
    }
}
