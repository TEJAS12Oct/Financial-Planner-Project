package com.tejas.financialplanner.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * One selected goal of a report, with the engine figures for that goal.
 * Holds no personal data. Hibernate creates this table from the annotations;
 * deleting a report deletes its goals (foreign key with ON DELETE CASCADE).
 */
@Entity
@Table(name = "financial_planner_selected_goals", uniqueConstraints = {
        @UniqueConstraint(name = "uq_financial_planner_goals_report_key", columnNames = {"report_id", "goal_key"}),
        @UniqueConstraint(name = "uq_financial_planner_goals_report_sequence",
                columnNames = {"report_id", "goal_sequence"})}, indexes = {
        @Index(name = "idx_financial_planner_selected_goals_report_id", columnList = "report_id"),
        @Index(name = "idx_financial_planner_selected_goals_goal_key", columnList = "goal_key"),
        @Index(name = "idx_financial_planner_selected_goals_goal_type", columnList = "goal_type"),
        @Index(name = "idx_financial_planner_selected_goals_created_at", columnList = "created_at DESC")})
@Check(name = "chk_financial_planner_selected_goals_amount", constraints = "amount > 0")
@Check(name = "chk_financial_planner_selected_goals_months", constraints = "months >= 0")
@Check(name = "chk_financial_planner_selected_goals_years", constraints = "years >= 0")
@Check(name = "chk_financial_planner_selected_goals_sequence", constraints = "goal_sequence > 0")
public class FinancialPlannerSelectedGoal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "report_id", columnDefinition = "bigint", nullable = false)
    private Long reportId;

    /**
     * Read-only link to the owning report. It exists so that Hibernate creates the
     * foreign key with ON DELETE CASCADE; the code sets {@link #reportId} instead.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "financial_planner_selected_goals_report_id_fkey"))
    @OnDelete(action = OnDeleteAction.CASCADE)
    private FinancialPlannerReport report;

    @Column(name = "goal_key", columnDefinition = "varchar(100)")
    private String goalKey;

    @Column(name = "goal_label", columnDefinition = "varchar(255)")
    private String goalLabel;

    @Column(name = "goal_type", columnDefinition = "varchar(30)")
    private String goalType;

    @Column(name = "category_title", columnDefinition = "varchar(255)")
    private String categoryTitle;

    @Column(name = "custom_name", columnDefinition = "varchar(255)")
    private String customName;

    @ColumnDefault("0")
    @Column(name = "amount", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal amount;

    @Column(name = "years", columnDefinition = "bigint")
    private Long years;

    @Column(name = "months", columnDefinition = "bigint")
    private Long months;

    @Column(name = "priority", columnDefinition = "text")
    private String priority;

    @Column(name = "sub_title", columnDefinition = "varchar(255)")
    private String subTitle;

    @Column(name = "title", columnDefinition = "text")
    private String title;

    @Column(name = "type", columnDefinition = "varchar(100)")
    private String type;

    @Column(name = "summary_title", columnDefinition = "varchar(255)")
    private String summaryTitle;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "summary", columnDefinition = "jsonb")
    private String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "recommendations", columnDefinition = "jsonb")
    private String recommendations;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "assumptions", columnDefinition = "jsonb")
    private String assumptions;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "feasibility", columnDefinition = "jsonb")
    private String feasibility;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "goal_table", columnDefinition = "jsonb")
    private String goalTable;

    @Column(name = "timeline", columnDefinition = "text")
    private String timeline;

    @Column(name = "target_amount", columnDefinition = "varchar(100)")
    private String targetAmount;

    @Column(name = "target_horizon", columnDefinition = "varchar(100)")
    private String targetHorizon;

    @Column(name = "future_corpus_needed", columnDefinition = "varchar(100)")
    private String futureCorpusNeeded;

    @Column(name = "lumpsum_needed_today", columnDefinition = "varchar(100)")
    private String lumpsumNeededToday;

    @Column(name = "monthly_s_ip_required", columnDefinition = "varchar(100)")
    private String monthlySipRequired;

    @Column(name = "years_months_left", columnDefinition = "varchar(100)")
    private String yearsMonthsLeft;

    @Column(name = "selected_timeline", columnDefinition = "varchar(100)")
    private String selectedTimeline;

    @Column(name = "achievable_timeline", columnDefinition = "varchar(100)")
    private String achievableTimeline;

    @Column(name = "extra_time_required", columnDefinition = "varchar(100)")
    private String extraTimeRequired;

    @Column(name = "current_monthly_savings", columnDefinition = "varchar(100)")
    private String currentMonthlySavings;

    @Column(name = "required_monthly_income", columnDefinition = "varchar(100)")
    private String requiredMonthlyIncome;

    @Column(name = "ai_advisory_note", columnDefinition = "text")
    private String aiAdvisoryNote;

    @Column(name = "expected_return", columnDefinition = "varchar(100)")
    private String expectedReturn;

    @Column(name = "inflation_used", columnDefinition = "varchar(100)")
    private String inflationUsed;

    @Column(name = "planning_style", columnDefinition = "varchar(100)")
    private String planningStyle;

    @Column(name = "goal_name", columnDefinition = "varchar(255)")
    private String goalName;

    @Column(name = "goal_type_display", columnDefinition = "varchar(100)")
    private String goalTypeDisplay;

    @Column(name = "target_amount_today", columnDefinition = "varchar(100)")
    private String targetAmountToday;

    @ColumnDefault("false")
    @Column(name = "is_retirement", columnDefinition = "boolean", nullable = false)
    private Boolean isRetirement;

    @ColumnDefault("false")
    @Column(name = "is_annual_budget", columnDefinition = "boolean", nullable = false)
    private Boolean isAnnualBudget;

    @ColumnDefault("1")
    @Column(name = "goal_sequence", columnDefinition = "integer", nullable = false)
    private Integer goalSequence;

    @CreationTimestamp(source = SourceType.DB)
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "created_at", columnDefinition = "timestamptz", nullable = false)
    private Instant createdAt;

    @UpdateTimestamp(source = SourceType.DB)
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "updated_at", columnDefinition = "timestamptz", nullable = false)
    private Instant updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getReportId() {
        return reportId;
    }

    public void setReportId(Long reportId) {
        this.reportId = reportId;
    }

    public String getGoalKey() {
        return goalKey;
    }

    public void setGoalKey(String goalKey) {
        this.goalKey = goalKey;
    }

    public String getGoalLabel() {
        return goalLabel;
    }

    public void setGoalLabel(String goalLabel) {
        this.goalLabel = goalLabel;
    }

    public String getGoalType() {
        return goalType;
    }

    public void setGoalType(String goalType) {
        this.goalType = goalType;
    }

    public String getCategoryTitle() {
        return categoryTitle;
    }

    public void setCategoryTitle(String categoryTitle) {
        this.categoryTitle = categoryTitle;
    }

    public String getCustomName() {
        return customName;
    }

    public void setCustomName(String customName) {
        this.customName = customName;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }

    public Long getYears() {
        return years;
    }

    public void setYears(Long years) {
        this.years = years;
    }

    public Long getMonths() {
        return months;
    }

    public void setMonths(Long months) {
        this.months = months;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getSubTitle() {
        return subTitle;
    }

    public void setSubTitle(String subTitle) {
        this.subTitle = subTitle;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getSummaryTitle() {
        return summaryTitle;
    }

    public void setSummaryTitle(String summaryTitle) {
        this.summaryTitle = summaryTitle;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getRecommendations() {
        return recommendations;
    }

    public void setRecommendations(String recommendations) {
        this.recommendations = recommendations;
    }

    public String getAssumptions() {
        return assumptions;
    }

    public void setAssumptions(String assumptions) {
        this.assumptions = assumptions;
    }

    public String getFeasibility() {
        return feasibility;
    }

    public void setFeasibility(String feasibility) {
        this.feasibility = feasibility;
    }

    public String getGoalTable() {
        return goalTable;
    }

    public void setGoalTable(String goalTable) {
        this.goalTable = goalTable;
    }

    public String getTimeline() {
        return timeline;
    }

    public void setTimeline(String timeline) {
        this.timeline = timeline;
    }

    public String getTargetAmount() {
        return targetAmount;
    }

    public void setTargetAmount(String targetAmount) {
        this.targetAmount = targetAmount;
    }

    public String getTargetHorizon() {
        return targetHorizon;
    }

    public void setTargetHorizon(String targetHorizon) {
        this.targetHorizon = targetHorizon;
    }

    public String getFutureCorpusNeeded() {
        return futureCorpusNeeded;
    }

    public void setFutureCorpusNeeded(String futureCorpusNeeded) {
        this.futureCorpusNeeded = futureCorpusNeeded;
    }

    public String getLumpsumNeededToday() {
        return lumpsumNeededToday;
    }

    public void setLumpsumNeededToday(String lumpsumNeededToday) {
        this.lumpsumNeededToday = lumpsumNeededToday;
    }

    public String getMonthlySipRequired() {
        return monthlySipRequired;
    }

    public void setMonthlySipRequired(String monthlySipRequired) {
        this.monthlySipRequired = monthlySipRequired;
    }

    public String getYearsMonthsLeft() {
        return yearsMonthsLeft;
    }

    public void setYearsMonthsLeft(String yearsMonthsLeft) {
        this.yearsMonthsLeft = yearsMonthsLeft;
    }

    public String getSelectedTimeline() {
        return selectedTimeline;
    }

    public void setSelectedTimeline(String selectedTimeline) {
        this.selectedTimeline = selectedTimeline;
    }

    public String getAchievableTimeline() {
        return achievableTimeline;
    }

    public void setAchievableTimeline(String achievableTimeline) {
        this.achievableTimeline = achievableTimeline;
    }

    public String getExtraTimeRequired() {
        return extraTimeRequired;
    }

    public void setExtraTimeRequired(String extraTimeRequired) {
        this.extraTimeRequired = extraTimeRequired;
    }

    public String getCurrentMonthlySavings() {
        return currentMonthlySavings;
    }

    public void setCurrentMonthlySavings(String currentMonthlySavings) {
        this.currentMonthlySavings = currentMonthlySavings;
    }

    public String getRequiredMonthlyIncome() {
        return requiredMonthlyIncome;
    }

    public void setRequiredMonthlyIncome(String requiredMonthlyIncome) {
        this.requiredMonthlyIncome = requiredMonthlyIncome;
    }

    public String getAiAdvisoryNote() {
        return aiAdvisoryNote;
    }

    public void setAiAdvisoryNote(String aiAdvisoryNote) {
        this.aiAdvisoryNote = aiAdvisoryNote;
    }

    public String getExpectedReturn() {
        return expectedReturn;
    }

    public void setExpectedReturn(String expectedReturn) {
        this.expectedReturn = expectedReturn;
    }

    public String getInflationUsed() {
        return inflationUsed;
    }

    public void setInflationUsed(String inflationUsed) {
        this.inflationUsed = inflationUsed;
    }

    public String getPlanningStyle() {
        return planningStyle;
    }

    public void setPlanningStyle(String planningStyle) {
        this.planningStyle = planningStyle;
    }

    public String getGoalName() {
        return goalName;
    }

    public void setGoalName(String goalName) {
        this.goalName = goalName;
    }

    public String getGoalTypeDisplay() {
        return goalTypeDisplay;
    }

    public void setGoalTypeDisplay(String goalTypeDisplay) {
        this.goalTypeDisplay = goalTypeDisplay;
    }

    public String getTargetAmountToday() {
        return targetAmountToday;
    }

    public void setTargetAmountToday(String targetAmountToday) {
        this.targetAmountToday = targetAmountToday;
    }

    public Boolean getIsRetirement() {
        return isRetirement;
    }

    public void setIsRetirement(Boolean isRetirement) {
        this.isRetirement = isRetirement;
    }

    public Boolean getIsAnnualBudget() {
        return isAnnualBudget;
    }

    public void setIsAnnualBudget(Boolean isAnnualBudget) {
        this.isAnnualBudget = isAnnualBudget;
    }

    public Integer getGoalSequence() {
        return goalSequence;
    }

    public void setGoalSequence(Integer goalSequence) {
        this.goalSequence = goalSequence;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
