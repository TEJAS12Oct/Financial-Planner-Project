package com.tejas.financialplanner.dto.request;

/** One goal chosen by the customer, as sent in {@code selected_goals_json}. */
public record SelectedGoal(
        String key,
        String label,
        String type,
        String categoryTitle,
        String timeline,
        double amount,
        int years,
        int months,
        String customName,
        boolean retirement,
        boolean annualBudget) {

    public SelectedGoal {
        key = nullToEmpty(key);
        label = nullToEmpty(label);
        type = nullToEmpty(type);
        categoryTitle = nullToEmpty(categoryTitle);
        timeline = nullToEmpty(timeline);
        customName = nullToEmpty(customName);
    }

    public SelectedGoal withKeyLabelType(String newKey, String newLabel, String newType) {
        return new SelectedGoal(newKey, newLabel, newType, categoryTitle, timeline, amount, years, months,
                customName, retirement, annualBudget);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
