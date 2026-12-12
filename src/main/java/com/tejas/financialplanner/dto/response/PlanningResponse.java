package com.tejas.financialplanner.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;
import java.util.Map;

/**
 * The planning engine's result, with a fixed JSON field order. Map-valued
 * fields use sorted keys.
 */
@JsonPropertyOrder({"success", "data", "message", "error"})
public record PlanningResponse(
        boolean success,
        Data data,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String message,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String error) {

    @JsonPropertyOrder({"common_recommendations", "common_recommendations_subtitle", "common_recommendations_title",
            "company_contact", "customer", "database_status", "email_status", "generated_at", "goal_type_engine",
            "insurance_investment", "pdf_status", "priority_roadmap", "report_pdf_path", "report_pdf_url",
            "reports", "score", "summary"})
    public record Data(
            @JsonProperty("common_recommendations") List<String> commonRecommendations,
            @JsonProperty("common_recommendations_subtitle") String commonRecommendationsSubtitle,
            @JsonProperty("common_recommendations_title") String commonRecommendationsTitle,
            @JsonProperty("company_contact") Map<String, Object> companyContact,
            /* Personal data: name, contact, email, age and city. */
            Map<String, Object> customer,
            @JsonProperty("database_status") DatabaseStatus databaseStatus,
            @JsonProperty("email_status") Map<String, Object> emailStatus,
            @JsonProperty("generated_at") String generatedAt,
            @JsonProperty("goal_type_engine") boolean goalTypeEngine,
            @JsonProperty("insurance_investment") Map<String, Object> insuranceInvestment,
            @JsonProperty("pdf_status") PdfStatus pdfStatus,
            @JsonProperty("priority_roadmap") List<String> priorityRoadmap,
            @JsonProperty("report_pdf_path") String reportPdfPath,
            @JsonProperty("report_pdf_url") String reportPdfUrl,
            List<GoalReport> reports,
            Score score,
            Map<String, Object> summary) {
    }

    @JsonPropertyOrder({"type", "title", "priority", "sub_title", "recommendations", "summary_title", "summary",
            "assumptions", "feasibility", "table"})
    public record GoalReport(
            String type,
            String title,
            String priority,
            @JsonProperty("sub_title") String subTitle,
            List<String> recommendations,
            @JsonProperty("summary_title") String summaryTitle,
            GoalSummary summary,
            GoalAssumptions assumptions,
            GoalFeasibility feasibility,
            List<GoalTable> table) {
    }

    @JsonPropertyOrder({"goal_name", "goal_type", "target_amount", "target_horizon", "timeline"})
    public record GoalSummary(
            @JsonProperty("goal_name") String goalName,
            @JsonProperty("goal_type") String goalType,
            @JsonProperty("target_amount") String targetAmount,
            @JsonProperty("target_horizon") String targetHorizon,
            String timeline) {
    }

    @JsonPropertyOrder({"expected_return", "inflation_used", "planning_style"})
    public record GoalAssumptions(
            @JsonProperty("expected_return") String expectedReturn,
            @JsonProperty("inflation_used") String inflationUsed,
            @JsonProperty("planning_style") String planningStyle) {
    }

    @JsonPropertyOrder({"title", "ai_advisory_note", "achievable_timeline_with_savings", "current_monthly_savings",
            "extra_time_required", "required_monthly_income", "selected_timeline"})
    public record GoalFeasibility(
            String title,
            @JsonProperty("ai_advisory_note") String aiAdvisoryNote,
            @JsonProperty("achievable_timeline_with_savings") String achievableTimelineWithSavings,
            @JsonProperty("current_monthly_savings") String currentMonthlySavings,
            @JsonProperty("extra_time_required") String extraTimeRequired,
            @JsonProperty("required_monthly_income") String requiredMonthlyIncome,
            @JsonProperty("selected_timeline") String selectedTimeline) {
    }

    @JsonPropertyOrder({"goal", "goal_type", "future_corpus_needed", "lumpsum_needed_today",
            "monthly_saving_required", "years_months_left"})
    public record GoalTable(
            String goal,
            @JsonProperty("goal_type") String goalType,
            @JsonProperty("future_corpus_needed") String futureCorpusNeeded,
            @JsonProperty("lumpsum_needed_today") String lumpsumNeededToday,
            @JsonProperty("monthly_saving_required") String monthlySavingRequired,
            @JsonProperty("years_months_left") String yearsMonthsLeft) {
    }

    @JsonPropertyOrder({"value", "label"})
    public record Score(int value, String label) {
    }

    @JsonPropertyOrder({"id", "saved", "report_pdf_url", "report_pdf_path", "message"})
    public record DatabaseStatus(
            int id,
            boolean saved,
            @JsonProperty("report_pdf_url") String reportPdfUrl,
            @JsonProperty("report_pdf_path") String reportPdfPath,
            String message) {
    }

    @JsonPropertyOrder({"saved", "report_pdf_url", "report_pdf_path"})
    public record PdfStatus(
            boolean saved,
            @JsonProperty("report_pdf_url") String reportPdfUrl,
            @JsonProperty("report_pdf_path") String reportPdfPath) {
    }
}
