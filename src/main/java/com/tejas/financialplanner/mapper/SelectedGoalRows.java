package com.tejas.financialplanner.mapper;

import com.tejas.financialplanner.entity.FinancialPlannerSelectedGoal;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalReport;
import com.tejas.financialplanner.dto.response.PlanningResponse.GoalTable;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Builds one {@code financial_planner_selected_goals} row per requested goal,
 * matched to the engine's goal report.
 */
public final class SelectedGoalRows {

    private SelectedGoalRows() {
    }

    public static List<FinancialPlannerSelectedGoal> build(long reportId, List<SelectedGoal> goals, List<GoalReport> reports,
                                                     ObjectMapper mapper) {
        List<FinancialPlannerSelectedGoal> rows = new ArrayList<>();
        boolean[] used = new boolean[reports.size()];
        for (int i = 0; i < goals.size(); i++) {
            SelectedGoal goal = goals.get(i);
            FinancialPlannerSelectedGoal row = baseRow(reportId, goal, i + 1, mapper);
            match(goal, reports, used).ifPresent(report -> enrich(row, report, mapper));
            applyFallbacks(row, goal);
            rows.add(row);
        }
        return rows;
    }

    private static FinancialPlannerSelectedGoal baseRow(long reportId, SelectedGoal goal, int sequence,
                                                        ObjectMapper mapper) {
        FinancialPlannerSelectedGoal row = new FinancialPlannerSelectedGoal();
        row.setReportId(reportId);
        row.setGoalKey(TextHelper.trim(goal.key()));
        row.setGoalLabel(TextHelper.trim(goal.label()));
        row.setGoalType(TextHelper.lowerTrim(goal.type()));
        row.setCategoryTitle(TextHelper.trim(goal.categoryTitle()));
        row.setCustomName(TextHelper.trim(goal.customName()));
        row.setAmount(BigDecimal.valueOf(goal.amount()));
        row.setYears((long) goal.years());
        row.setMonths((long) goal.months());
        row.setIsRetirement(goal.retirement());
        row.setIsAnnualBudget(goal.annualBudget());
        row.setGoalSequence(sequence);
        row.setSummary(json(mapper, Map.of()));
        row.setRecommendations(json(mapper, List.of()));
        row.setAssumptions(json(mapper, Map.of()));
        row.setFeasibility(json(mapper, Map.of()));
        row.setGoalTable(json(mapper, List.of()));
        return row;
    }

    private static void enrich(FinancialPlannerSelectedGoal row, GoalReport report, ObjectMapper mapper) {
        GoalTable first = report.table().isEmpty() ? null : report.table().get(0);
        row.setPriority(report.priority());
        row.setSubTitle(report.subTitle());
        row.setTitle(report.title());
        row.setType(report.type());
        row.setSummaryTitle(report.summaryTitle());
        row.setSummary(json(mapper, report.summary()));
        row.setRecommendations(json(mapper, report.recommendations()));
        row.setAssumptions(json(mapper, report.assumptions()));
        row.setFeasibility(json(mapper, report.feasibility()));
        row.setGoalTable(json(mapper, report.table()));
        row.setTimeline(report.summary().timeline());
        row.setTargetAmount(report.summary().targetAmount());
        row.setTargetHorizon(report.summary().targetHorizon());
        if (first != null) {
            row.setFutureCorpusNeeded(first.futureCorpusNeeded());
            row.setLumpsumNeededToday(first.lumpsumNeededToday());
            row.setMonthlySipRequired(first.monthlySavingRequired());
            row.setYearsMonthsLeft(first.yearsMonthsLeft());
        }
        row.setSelectedTimeline(report.feasibility().selectedTimeline());
        row.setAchievableTimeline(report.feasibility().achievableTimelineWithSavings());
        row.setExtraTimeRequired(report.feasibility().extraTimeRequired());
        row.setCurrentMonthlySavings(report.feasibility().currentMonthlySavings());
        row.setRequiredMonthlyIncome(report.feasibility().requiredMonthlyIncome());
        row.setAiAdvisoryNote(report.feasibility().aiAdvisoryNote());
        row.setExpectedReturn(report.assumptions().expectedReturn());
        row.setInflationUsed(report.assumptions().inflationUsed());
        row.setPlanningStyle(report.assumptions().planningStyle());
        row.setGoalName(report.summary().goalName());
        row.setGoalTypeDisplay(report.summary().goalType());
        row.setTargetAmountToday(report.summary().targetAmount());
    }

    /** Request values fill anything the engine did not provide. */
    private static void applyFallbacks(FinancialPlannerSelectedGoal row, SelectedGoal goal) {
        if (isBlank(row.getGoalLabel())) {
            row.setGoalLabel(goal.key());
        }
        if (isBlank(row.getSubTitle())) {
            row.setSubTitle(row.getGoalLabel());
        }
        if (isBlank(row.getGoalName())) {
            row.setGoalName(row.getGoalLabel());
        }
        if (isBlank(row.getGoalTypeDisplay())) {
            row.setGoalTypeDisplay(row.getGoalType());
        }
        if (isBlank(row.getType())) {
            row.setType(row.getGoalKey());
        }
        if (isBlank(row.getTargetAmount())) {
            row.setTargetAmount(goal.amount() <= 0 ? "" : NumberHelper.formatInr(goal.amount()));
        }
        if (isBlank(row.getTargetAmountToday())) {
            row.setTargetAmountToday(row.getTargetAmount());
        }
    }

    /** First report whose name matches the goal's key, label or custom name; else the first unused one. */
    static Optional<GoalReport> match(SelectedGoal goal, List<GoalReport> reports, boolean[] used) {
        List<String> requestValues = List.of(normalizeKey(goal.key()), normalizeKey(goal.label()),
                normalizeKey(goal.customName()));
        for (int i = 0; i < reports.size(); i++) {
            if (used[i]) {
                continue;
            }
            GoalReport report = reports.get(i);
            List<String> reportValues = List.of(normalizeKey(report.type()), normalizeKey(report.subTitle()),
                    normalizeKey(report.title()), normalizeKey(report.summary().goalName()));
            if (requestValues.stream().anyMatch(value -> matches(value, reportValues))) {
                used[i] = true;
                return Optional.of(report);
            }
        }
        for (int i = 0; i < reports.size(); i++) {
            if (!used[i]) {
                used[i] = true;
                return Optional.of(reports.get(i));
            }
        }
        return Optional.empty();
    }

    private static boolean matches(String requestValue, List<String> reportValues) {
        if (requestValue.isEmpty()) {
            return false;
        }
        return reportValues.stream().anyMatch(value -> !value.isEmpty()
                && (requestValue.contains(value) || value.contains(requestValue)));
    }

    public static String normalizeKey(String value) {
        String key = TextHelper.trim(value).toLowerCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_')
                .replace("planning", "")
                .replace("financial", "")
                .replace("report", "")
                .replace("chart", "");
        while (key.contains("__")) {
            key = key.replace("__", "_");
        }
        int start = 0;
        int end = key.length();
        while (start < end && key.charAt(start) == '_') {
            start++;
        }
        while (end > start && key.charAt(end - 1) == '_') {
            end--;
        }
        return key.substring(start, end);
    }

    private static boolean isBlank(String value) {
        return value == null || TextHelper.isBlank(value);
    }

    private static String json(ObjectMapper mapper, Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("goal details could not be serialized", e);
        }
    }
}
