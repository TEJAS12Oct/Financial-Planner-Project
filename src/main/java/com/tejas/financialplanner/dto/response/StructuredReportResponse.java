package com.tejas.financialplanner.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;
import java.util.Map;

/**
 * Body returned by {@code POST /report-json} and stored as the report's
 * response payload. Field names and order are fixed; the per-goal
 * blocks use display labels such as "Goal Name" as their JSON keys.
 */
@JsonPropertyOrder({"api_version", "data", "message", "response_type", "success"})
public record StructuredReportResponse(
        @JsonProperty("api_version") String apiVersion,
        Data data,
        String message,
        @JsonProperty("response_type") String responseType,
        boolean success) {

    @JsonPropertyOrder({"common_recommendations", "common_recommendations_subtitle", "common_recommendations_title",
            "company_contact", "customer", "generated_at", "goal_type_engine", "insurance_investment",
            "priority_roadmap", "reports", "score", "summary"})
    public record Data(
            @JsonProperty("common_recommendations") List<String> commonRecommendations,
            @JsonProperty("common_recommendations_subtitle") String commonRecommendationsSubtitle,
            @JsonProperty("common_recommendations_title") String commonRecommendationsTitle,
            @JsonProperty("company_contact") Map<String, Object> companyContact,
            /* Personal data: name, contact, email, age and city. */
            Map<String, Object> customer,
            @JsonProperty("generated_at") String generatedAt,
            @JsonProperty("goal_type_engine") boolean goalTypeEngine,
            @JsonProperty("insurance_investment") Map<String, Object> insuranceInvestment,
            @JsonProperty("priority_roadmap") List<String> priorityRoadmap,
            List<GoalReport> reports,
            Score score,
            Map<String, Object> summary) {
    }

    @JsonPropertyOrder({"label", "value"})
    public record Score(String label, int value) {
    }

    @JsonPropertyOrder({"assumptions", "feasibility", "priority", "recommendations", "sub_title", "summary",
            "summary_title", "table", "title", "type"})
    public record GoalReport(
            Assumptions assumptions,
            Feasibility feasibility,
            String priority,
            List<String> recommendations,
            @JsonProperty("sub_title") String subTitle,
            Summary summary,
            @JsonProperty("summary_title") String summaryTitle,
            List<Table> table,
            String title,
            String type) {
    }

    @JsonPropertyOrder({"Expected Return", "Inflation Used", "Planning Style"})
    public record Assumptions(
            @JsonProperty("Expected Return") String expectedReturn,
            @JsonProperty("Inflation Used") String inflationUsed,
            @JsonProperty("Planning Style") String planningStyle) {
    }

    @JsonPropertyOrder({"Tejas Advisory Note", "Achievable Timeline With Current Savings", "Current Monthly Savings",
            "Extra Time Required", "Required Monthly Income To Keep Same Timeline", "Selected Timeline", "title"})
    public record Feasibility(
            @JsonProperty("Tejas Advisory Note") String advisoryNote,
            @JsonProperty("Achievable Timeline With Current Savings") String achievableTimeline,
            @JsonProperty("Current Monthly Savings") String currentMonthlySavings,
            @JsonProperty("Extra Time Required") String extraTimeRequired,
            @JsonProperty("Required Monthly Income To Keep Same Timeline") String requiredMonthlyIncome,
            @JsonProperty("Selected Timeline") String selectedTimeline,
            String title) {
    }

    @JsonPropertyOrder({"Goal Name", "Goal Type", "Target Amount / Today's Cost", "Target Horizon", "Timeline"})
    public record Summary(
            @JsonProperty("Goal Name") String goalName,
            @JsonProperty("Goal Type") String goalType,
            @JsonProperty("Target Amount / Today's Cost") String targetAmount,
            @JsonProperty("Target Horizon") String targetHorizon,
            @JsonProperty("Timeline") String timeline) {
    }

    @JsonPropertyOrder({"Future Corpus Needed", "Goal", "Goal Type", "Lumpsum Needed Today",
            "Monthly Saving / SIP Required", "Years / Months Left"})
    public record Table(
            @JsonProperty("Future Corpus Needed") String futureCorpusNeeded,
            @JsonProperty("Goal") String goal,
            @JsonProperty("Goal Type") String goalType,
            @JsonProperty("Lumpsum Needed Today") String lumpsumNeededToday,
            @JsonProperty("Monthly Saving / SIP Required") String monthlySavingRequired,
            @JsonProperty("Years / Months Left") String yearsMonthsLeft) {
    }
}
