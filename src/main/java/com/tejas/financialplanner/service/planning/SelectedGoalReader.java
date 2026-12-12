package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.exception.RequestParseException;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

/** Reads one goal object from {@code selected_goals_json} with strict type rules. */
final class SelectedGoalReader {

    private static final Set<String> TEXT_FIELDS =
            Set.of("key", "label", "type", "categoryTitle", "timeline", "customName");
    private static final Set<String> BOOLEAN_FIELDS = Set.of("retirement", "annualBudget");

    private SelectedGoalReader() {
    }

    static SelectedGoal read(JsonNode goal) throws RequestParseException {
        if (goal.isNull()) {
            return new SelectedGoal("", "", "", "", "", 0, 0, 0, "", false, false);
        }
        if (!goal.isObject()) {
            throw new RequestParseException("each goal must be a JSON object");
        }
        checkFieldTypes(goal);

        return new SelectedGoal(
                text(goal, "key"),
                text(goal, "label"),
                text(goal, "type"),
                text(goal, "categoryTitle"),
                text(goal, "timeline"),
                goal.hasNonNull("amount") ? goal.get("amount").doubleValue() : 0,
                flexibleInt(goal.get("years"), "years"),
                flexibleInt(goal.get("months"), "months"),
                text(goal, "customName"),
                goal.hasNonNull("retirement") && goal.get("retirement").booleanValue(),
                goal.hasNonNull("annualBudget") && goal.get("annualBudget").booleanValue());
    }

    /** Type errors are reported in document order. */
    private static void checkFieldTypes(JsonNode goal) throws RequestParseException {
        for (Map.Entry<String, JsonNode> field : goal.properties()) {
            String name = field.getKey();
            JsonNode value = field.getValue();
            if (value.isNull()) {
                continue;
            }
            if (TEXT_FIELDS.contains(name) && !value.isTextual()) {
                throw new RequestParseException(name + " must be a string");
            }
            if ("amount".equals(name) && !(value.isNumber() && Double.isFinite(value.doubleValue()))) {
                throw new RequestParseException("amount must be a number");
            }
            if (BOOLEAN_FIELDS.contains(name) && !value.isBoolean()) {
                throw new RequestParseException(name + " must be true or false");
            }
        }
    }

    private static String text(JsonNode goal, String name) {
        JsonNode value = goal.get(name);
        return value == null || value.isNull() ? "" : value.asText();
    }

    /** Accepts a whole JSON number, a numeric string, "", null or absent (0). */
    static int flexibleInt(JsonNode value, String field) throws RequestParseException {
        if (value == null || value.isNull()) {
            return 0;
        }
        if (value.isIntegralNumber() && value.canConvertToInt()) {
            return value.intValue();
        }
        if (value.isTextual()) {
            String text = TextHelper.trim(value.asText());
            if (text.isEmpty()) {
                return 0;
            }
            OptionalLong parsed = NumberHelper.parseInt(text);
            if (parsed.isPresent() && parsed.getAsLong() >= Integer.MIN_VALUE
                    && parsed.getAsLong() <= Integer.MAX_VALUE) {
                return (int) parsed.getAsLong();
            }
        }
        throw new RequestParseException(field + " must be a whole number or an empty string");
    }
}
