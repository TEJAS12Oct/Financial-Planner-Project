package com.tejas.financialplanner.mapper;

import com.tejas.financialplanner.dto.response.StructuredReportResponse;
import com.tejas.financialplanner.service.planning.FinancialScore;
import com.tejas.financialplanner.service.planning.PlanningEngine;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import java.util.List;
import java.util.Map;

/** Builds the {@code /report-json} body from the engine result. */
public final class StructuredReportMapper {

    public static final String MESSAGE = "Structured financial planner JSON generated successfully. PDF generation and "
            + "email delivery started in the background.";

    private StructuredReportMapper() {
    }

    public static StructuredReportResponse toStructured(PlanningResponse planning) {
        PlanningResponse.Data data = planning.data();
        List<StructuredReportResponse.GoalReport> reports = data.reports().stream()
                .map(StructuredReportMapper::goalReport)
                .toList();
        return new StructuredReportResponse(
                PlanningEngine.RESPONSE_SCHEMA_VERSION,
                new StructuredReportResponse.Data(
                        orEmpty(data.commonRecommendations()),
                        data.commonRecommendationsSubtitle(),
                        data.commonRecommendationsTitle(),
                        orEmpty(data.companyContact()),
                        orEmpty(data.customer()),
                        data.generatedAt(),
                        data.goalTypeEngine(),
                        orEmpty(data.insuranceInvestment()),
                        orEmpty(data.priorityRoadmap()),
                        reports,
                        new StructuredReportResponse.Score(FinancialScore.label(data.score().value()),
                                data.score().value()),
                        orEmpty(data.summary())),
                MESSAGE,
                "structured_json",
                true);
    }

    private static StructuredReportResponse.GoalReport goalReport(PlanningResponse.GoalReport report) {
        List<StructuredReportResponse.Table> tables = report.table().stream()
                .map(row -> new StructuredReportResponse.Table(row.futureCorpusNeeded(), row.goal(), row.goalType(),
                        row.lumpsumNeededToday(), row.monthlySavingRequired(), row.yearsMonthsLeft()))
                .toList();
        PlanningResponse.GoalFeasibility feasibility = report.feasibility();
        PlanningResponse.GoalSummary summary = report.summary();
        return new StructuredReportResponse.GoalReport(
                new StructuredReportResponse.Assumptions(report.assumptions().expectedReturn(),
                        report.assumptions().inflationUsed(), report.assumptions().planningStyle()),
                new StructuredReportResponse.Feasibility(feasibility.aiAdvisoryNote(),
                        feasibility.achievableTimelineWithSavings(), feasibility.currentMonthlySavings(),
                        feasibility.extraTimeRequired(), feasibility.requiredMonthlyIncome(),
                        feasibility.selectedTimeline(), feasibility.title()),
                report.priority(),
                orEmpty(report.recommendations()),
                report.subTitle(),
                new StructuredReportResponse.Summary(summary.goalName(), summary.goalType(), summary.targetAmount(),
                        summary.targetHorizon(), summary.timeline()),
                report.summaryTitle(),
                tables,
                report.title(),
                report.type());
    }

    private static <T> List<T> orEmpty(List<T> value) {
        return value == null ? List.of() : value;
    }

    private static Map<String, Object> orEmpty(Map<String, Object> value) {
        return value == null ? Map.of() : value;
    }
}
