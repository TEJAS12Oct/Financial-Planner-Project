package com.tejas.financialplanner.validation;

import com.tejas.financialplanner.exception.ValidationException;
import com.tejas.financialplanner.dto.request.GoalFlow;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import com.tejas.financialplanner.validation.GoalCatalog.GoalDefinition;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Rules for goal_selection_mode and each selected goal. */
final class GoalRules {

    private static final String SUPPORTED_MODES = "instant, short, long, create_your_own";
    private static final Pattern TIMELINE =
            Pattern.compile("(?i)^[ \\t\\n\\f\\r]*(?:within[ \\t\\n\\f\\r]+)?([0-9]+)[ \\t\\n\\f\\r]*"
                    + "(month|months|year|years)[ \\t\\n\\f\\r]*$");

    private GoalRules() {
    }

    /** A mode is required; instant/short/long modes allow only goals of that type. */
    static void validateModeAndTypes(FinancialPlannerRequest request) throws ValidationException {
        String mode = GoalFlow.normalizeMode(request.get(RequestField.GOAL_SELECTION_MODE));
        if (mode.isEmpty()) {
            throw new ValidationException("goal_selection_mode is required and must be one of: " + SUPPORTED_MODES);
        }
        if (!Set.of(GoalFlow.INSTANT, GoalFlow.SHORT, GoalFlow.LONG, GoalFlow.CREATE_YOUR_OWN).contains(mode)) {
            throw new ValidationException("goal_selection_mode '" + request.get(RequestField.GOAL_SELECTION_MODE)
                    + "' is invalid; supported values are: " + SUPPORTED_MODES);
        }
        if (GoalFlow.CREATE_YOUR_OWN.equals(mode)) {
            return;
        }
        List<SelectedGoal> goals = request.selectedGoals();
        for (int i = 0; i < goals.size(); i++) {
            SelectedGoal goal = goals.get(i);
            if (!TextHelper.lowerTrim(goal.type()).equals(mode)) {
                throw new ValidationException(String.format(
                        "selected_goals_json[%d].type '%s' is not allowed when goal_selection_mode is '%s'; "
                                + "only '%s' goals are allowed. Use goal_selection_mode 'create_your_own' to "
                                + "select multiple goal types", i, goal.type(), mode, mode));
            }
        }
    }

    static void validateSelectedGoals(List<SelectedGoal> goals) throws ValidationException {
        if (goals.isEmpty()) {
            throw new ValidationException("selected_goals_json must contain at least one goal");
        }
        Set<String> seenKeys = new HashSet<>();
        for (int i = 0; i < goals.size(); i++) {
            validateGoal(i, goals.get(i), seenKeys);
        }
    }

    private static void validateGoal(int index, SelectedGoal goal, Set<String> seenKeys) throws ValidationException {
        String prefix = "selected_goals_json[" + index + "]";
        String key = TextHelper.lowerTrim(goal.key());
        String label = TextHelper.trim(goal.label());
        String type = TextHelper.lowerTrim(goal.type());

        if (type.isEmpty()) {
            throw new ValidationException(prefix + ".type is required");
        }
        if (!type.equals(GoalFlow.INSTANT) && !type.equals(GoalFlow.SHORT) && !type.equals(GoalFlow.LONG)) {
            throw new ValidationException(prefix + ".type '" + goal.type()
                    + "' is invalid; supported types are: instant, short, long");
        }
        if (key.isEmpty()) {
            throw new ValidationException(prefix + ".key is required for type '" + type + "'");
        }
        GoalDefinition definition = definitionFor(index, goal, type);

        if (!seenKeys.add(key)) {
            throw new ValidationException(prefix + ".key '" + key + "' must be unique");
        }
        if (label.isEmpty()) {
            throw new ValidationException(prefix + ".label is required for " + type + " goal key '" + key + "'");
        }
        if (!label.equals(definition.label())) {
            throw new ValidationException(String.format("%s.label '%s' is invalid for %s goal key '%s'; "
                    + "expected label is '%s'", prefix, label, type, key, definition.label()));
        }
        if (goal.amount() <= 0) {
            throw new ValidationException(prefix + ".amount must be greater than 0");
        }
        validateTimeline(prefix, goal, definition, type, key);
        validateDuration(prefix, goal, definition, type, key);
        if ("others".equals(key) && TextHelper.isBlank(goal.customName())) {
            throw new ValidationException(prefix + ".customName is required for instant goal key 'others'");
        }
    }

    private static GoalDefinition definitionFor(int index, SelectedGoal goal, String type) throws ValidationException {
        String supported = String.join(", ", GoalCatalog.keysOfType(type));
        GoalDefinition definition = GoalCatalog.find(goal.key()).orElseThrow(() -> new ValidationException(
                String.format("selected_goals_json[%d].key '%s' is invalid for type '%s'; supported %s goal keys are: %s",
                        index, goal.key(), type, type, supported)));
        if (!definition.type().equals(type)) {
            throw new ValidationException(String.format(
                    "selected_goals_json[%d].key '%s' is invalid for type '%s'; the goal '%s' belongs to type '%s'. "
                            + "Select type '%s'. Supported %s goal keys are: %s",
                    index, goal.key(), type, definition.key(), definition.type(), definition.type(), type,
                    supported));
        }
        return definition;
    }

    /** The text timeline must agree with the numeric months (instant) or years (short/long). */
    private static void validateTimeline(String prefix, SelectedGoal goal, GoalDefinition definition, String type,
                                         String key) throws ValidationException {
        String timeline = TextHelper.trim(goal.timeline());
        if (timeline.isEmpty()) {
            throw new ValidationException(prefix + ".timeline is required for " + type + " goal key '" + key + "'");
        }
        Matcher matcher = TIMELINE.matcher(timeline);
        if (!matcher.matches()) {
            if (GoalFlow.INSTANT.equals(type)) {
                throw new ValidationException(prefix + ".timeline must be in month format, for example "
                        + "'12 Months', for instant goal key '" + key + "'");
            }
            throw new ValidationException(prefix + ".timeline must be in year format, for example '"
                    + definition.minYears() + " Years', for " + type + " goal key '" + key + "'");
        }
        OptionalLong parsed = NumberHelper.parseInt(matcher.group(1));
        if (parsed.isEmpty()) {
            throw new ValidationException(prefix + ".timeline contains an invalid numeric value");
        }
        long value = parsed.getAsLong();
        String unit = matcher.group(2).toLowerCase(java.util.Locale.ROOT);

        if (GoalFlow.INSTANT.equals(type)) {
            if (!unit.startsWith("month")) {
                throw new ValidationException(prefix + ".timeline must use Months for instant goal key '" + key + "'");
            }
            if (value < definition.minMonths() || value > definition.maxMonths()) {
                throw new ValidationException(prefix + ".timeline must be between " + definition.minMonths()
                        + " and " + definition.maxMonths() + " Months for instant goal key '" + key + "'");
            }
            if (goal.months() != value) {
                throw new ValidationException(prefix + ".timeline '" + timeline + "' does not match months="
                        + goal.months() + " for instant goal key '" + key + "'");
            }
            return;
        }
        if (!unit.startsWith("year")) {
            throw new ValidationException(prefix + ".timeline must use Years for " + type + " goal key '" + key + "'");
        }
        if (value < definition.minYears() || value > definition.maxYears()) {
            throw new ValidationException(prefix + ".timeline must be between " + definition.minYears() + " and "
                    + definition.maxYears() + " Years for " + type + " goal key '" + key + "'");
        }
        if (goal.years() != value) {
            throw new ValidationException(prefix + ".timeline '" + timeline + "' does not match years="
                    + goal.years() + " for " + type + " goal key '" + key + "'");
        }
    }

    private static void validateDuration(String prefix, SelectedGoal goal, GoalDefinition definition, String type,
                                         String key) throws ValidationException {
        if (GoalFlow.INSTANT.equals(type)) {
            if (goal.months() < definition.minMonths() || goal.months() > definition.maxMonths()) {
                throw new ValidationException(prefix + ".months must be between " + definition.minMonths() + " and "
                        + definition.maxMonths() + " for instant goal key '" + key + "'");
            }
            if (goal.years() != 0) {
                throw new ValidationException(prefix + ".years must not be provided for instant goal key '" + key + "'");
            }
            return;
        }
        if (goal.years() < definition.minYears() || goal.years() > definition.maxYears()) {
            throw new ValidationException(prefix + ".years must be between " + definition.minYears() + " and "
                    + definition.maxYears() + " for " + type + " goal key '" + key + "'");
        }
        if (goal.months() != 0) {
            throw new ValidationException(prefix + ".months must not be provided for " + type + " goal key '" + key + "'");
        }
    }
}
