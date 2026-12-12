package com.tejas.financialplanner.entity;

import com.tejas.financialplanner.security.crypto.EncryptedStringConverter;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Check;
import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.Comment;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SourceType;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

/**
 * One financial-plan request and everything produced for it: the request,
 * the engine output, the stored response and the PDF, email and storage status.
 *
 * <p>Personal data is encrypted by {@link EncryptedStringConverter}; those fields
 * are marked {@code // PII} and carry a database column comment.
 *
 * <p>Hibernate creates this table from the annotations ({@code ddl-auto: update}):
 * the columns, check rules and indexes below. Timestamps are taken from the database clock.
 */
@Entity
@Table(name = "financial_planner_reports", indexes = {
        @Index(name = "idx_financial_planner_reports_user_id", columnList = "user_id"),
        @Index(name = "idx_financial_planner_reports_status", columnList = "status"),
        @Index(name = "idx_financial_planner_reports_request_type", columnList = "request_type"),
        @Index(name = "idx_financial_planner_reports_pdf_status", columnList = "pdf_status"),
        @Index(name = "idx_financial_planner_reports_storage_status", columnList = "storage_status"),
        @Index(name = "idx_financial_planner_reports_created_at", columnList = "created_at DESC")})
@Check(name = "chk_financial_planner_reports_children_count", constraints = "children_count >= 0")
@Check(name = "chk_financial_planner_reports_dependents", constraints = "dependents >= 0")
@Check(name = "chk_financial_planner_reports_spouse_age", constraints = "spouse_age >= 0")
@Check(name = "chk_financial_planner_reports_financial_values", constraints = "monthly_income >= 0 "
        + "AND monthly_expenses >= 0 AND monthly_savings >= 0 AND spouse_income >= 0 "
        + "AND existing_life_term_cover >= 0 AND existing_health_cover >= 0 "
        + "AND existing_critical_cover >= 0 AND existing_personal_cover >= 0")
public class FinancialPlannerReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", columnDefinition = "bigint")
    private Long userId;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted by the application")
    @Column(name = "full_name", columnDefinition = "text", nullable = false)
    private String fullName;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted by the application")
    @Column(name = "contact", columnDefinition = "text", nullable = false)
    private String contact;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted by the application")
    @Column(name = "email", columnDefinition = "text", nullable = false)
    private String email;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted by the application")
    @Column(name = "dob", columnDefinition = "text", nullable = false)
    private String dob;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted by the application")
    @Column(name = "city", columnDefinition = "text", nullable = false)
    private String city;

    @Column(name = "marital_status", columnDefinition = "varchar(30)")
    private String maritalStatus;

    @ColumnDefault("0")
    @Column(name = "dependents", columnDefinition = "integer", nullable = false)
    private Integer dependents;

    @ColumnDefault("0")
    @Column(name = "children_count", columnDefinition = "integer", nullable = false)
    private Integer childrenCount;

    @ColumnDefault("0")
    @Column(name = "monthly_income", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal monthlyIncome;

    @ColumnDefault("0")
    @Column(name = "monthly_expenses", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal monthlyExpenses;

    @ColumnDefault("0")
    @Column(name = "monthly_savings", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal monthlySavings;

    @ColumnDefault("0")
    @Column(name = "spouse_income", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal spouseIncome;

    @Column(name = "spouse_age", columnDefinition = "bigint")
    private Long spouseAge;

    @Column(name = "risk_appetite", columnDefinition = "varchar(30)")
    private String riskAppetite;

    @Column(name = "investment_experience", columnDefinition = "varchar(50)")
    private String investmentExperience;

    @ColumnDefault("false")
    @Column(name = "existing_life_term", columnDefinition = "boolean", nullable = false)
    private Boolean existingLifeTerm;

    @ColumnDefault("false")
    @Column(name = "existing_health", columnDefinition = "boolean", nullable = false)
    private Boolean existingHealth;

    @ColumnDefault("false")
    @Column(name = "existing_critical", columnDefinition = "boolean", nullable = false)
    private Boolean existingCritical;

    @ColumnDefault("false")
    @Column(name = "existing_personal", columnDefinition = "boolean", nullable = false)
    private Boolean existingPersonal;

    @ColumnDefault("0")
    @Column(name = "existing_life_term_cover", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal existingLifeTermCover;

    @ColumnDefault("0")
    @Column(name = "existing_health_cover", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal existingHealthCover;

    @ColumnDefault("0")
    @Column(name = "existing_critical_cover", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal existingCriticalCover;

    @ColumnDefault("0")
    @Column(name = "existing_personal_cover", columnDefinition = "numeric(18,2)", nullable = false)
    private BigDecimal existingPersonalCover;

    @ColumnDefault("0")
    @Column(name = "education1_inflation", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal education1Inflation;

    @ColumnDefault("0")
    @Column(name = "education1_lumpsum_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal education1LumpsumReturn;

    @ColumnDefault("0")
    @Column(name = "education1_s_ip_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal education1SipReturn;

    @Column(name = "education1_target_age", columnDefinition = "bigint")
    private Long education1TargetAge;

    @ColumnDefault("0")
    @Column(name = "marriage1_inflation", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal marriage1Inflation;

    @ColumnDefault("0")
    @Column(name = "marriage1_lumpsum_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal marriage1LumpsumReturn;

    @ColumnDefault("0")
    @Column(name = "marriage1_s_ip_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal marriage1SipReturn;

    @Column(name = "marriage1_target_age", columnDefinition = "bigint")
    private Long marriage1TargetAge;

    @ColumnDefault("0")
    @Column(name = "retirement_inflation", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal retirementInflation;

    @ColumnDefault("0")
    @Column(name = "retirement_pre_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal retirementPreReturn;

    @ColumnDefault("0")
    @Column(name = "retirement_post_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal retirementPostReturn;

    @ColumnDefault("0")
    @Column(name = "wealth_inflation", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal wealthInflation;

    @ColumnDefault("0")
    @Column(name = "wealth_lumpsum_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal wealthLumpsumReturn;

    @ColumnDefault("0")
    @Column(name = "wealth_s_ip_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal wealthSipReturn;

    @ColumnDefault("0")
    @Column(name = "generic_goal_inflation", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal genericGoalInflation;

    @ColumnDefault("0")
    @Column(name = "generic_goal_lumpsum_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal genericGoalLumpsumReturn;

    @ColumnDefault("0")
    @Column(name = "generic_goal_s_ip_return", columnDefinition = "numeric(5,2)", nullable = false)
    private BigDecimal genericGoalSipReturn;

    @Column(name = "score_value", columnDefinition = "bigint")
    private Long scoreValue;

    @Column(name = "score_label", columnDefinition = "varchar(100)")
    private String scoreLabel;

    @ColumnDefault("'report_requested'")
    @Column(name = "status", columnDefinition = "varchar(50)", nullable = false)
    private String status;

    @Column(name = "request_type", columnDefinition = "varchar(50)")
    private String requestType;

    @Column(name = "calculation_engine", columnDefinition = "text")
    private String calculationEngine;

    @ColumnDefault("0")
    @Column(name = "calculation_status_code", columnDefinition = "integer", nullable = false)
    private Integer calculationStatusCode;

    @Column(name = "calculation_error_code", columnDefinition = "varchar(100)")
    private String calculationErrorCode;

    @Column(name = "calculation_error_message", columnDefinition = "text")
    private String calculationErrorMessage;

    @Column(name = "failed_module", columnDefinition = "varchar(100)")
    private String failedModule;

    @Column(name = "calculation_engine_version", columnDefinition = "varchar(50)")
    private String calculationEngineVersion;

    @Column(name = "assumption_version", columnDefinition = "varchar(50)")
    private String assumptionVersion;

    @Column(name = "response_schema_version", columnDefinition = "varchar(50)")
    private String responseSchemaVersion;

    @Column(name = "pdf_status", columnDefinition = "varchar(50)")
    private String pdfStatus;

    @Column(name = "storage_status", columnDefinition = "varchar(50)")
    private String storageStatus;

    @Column(name = "report_pdf_url", columnDefinition = "text")
    private String reportPdfUrl;

    @Column(name = "report_pdf_path", columnDefinition = "text")
    private String reportPdfPath;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII (child names and DOBs), encrypted JSON")
    @Column(name = "children_json", columnDefinition = "text")
    private String childrenJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "selected_goals_json", columnDefinition = "jsonb")
    private String selectedGoalsJson;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted JSON")
    @Column(name = "request_payload", columnDefinition = "text")
    private String requestPayload;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted JSON")
    @Column(name = "calculation_payload", columnDefinition = "text")
    private String calculationPayload;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted JSON")
    @Column(name = "response_payload", columnDefinition = "text")
    private String responsePayload;

    @Column(name = "common_recommendations_title", columnDefinition = "text")
    private String commonRecommendationsTitle;

    @Column(name = "common_recommendations_subtitle", columnDefinition = "text")
    private String commonRecommendationsSubtitle;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "common_recommendations", columnDefinition = "jsonb")
    private String commonRecommendations;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "priority_roadmap", columnDefinition = "jsonb")
    private String priorityRoadmap;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "company_contact", columnDefinition = "jsonb")
    private String companyContact;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII, encrypted JSON")
    @Column(name = "customer", columnDefinition = "text")
    private String customer;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "insurance_investment", columnDefinition = "jsonb")
    private String insuranceInvestment;

    // PII: encrypted at rest
    @Convert(converter = EncryptedStringConverter.class)
    @Comment("PII (recipient address), encrypted JSON")
    @Column(name = "email_status", columnDefinition = "text")
    private String emailStatus;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "database_status", columnDefinition = "jsonb")
    private String databaseStatus;

    @Column(name = "generated_at", columnDefinition = "timestamptz")
    private Instant generatedAt;

    @ColumnDefault("false")
    @Column(name = "goal_type_engine", columnDefinition = "boolean", nullable = false)
    private Boolean goalTypeEngine;

    @Column(name = "error_message", columnDefinition = "text")
    private String errorMessage;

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

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getContact() {
        return contact;
    }

    public void setContact(String contact) {
        this.contact = contact;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getDob() {
        return dob;
    }

    public void setDob(String dob) {
        this.dob = dob;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public String getMaritalStatus() {
        return maritalStatus;
    }

    public void setMaritalStatus(String maritalStatus) {
        this.maritalStatus = maritalStatus;
    }

    public Integer getDependents() {
        return dependents;
    }

    public void setDependents(Integer dependents) {
        this.dependents = dependents;
    }

    public Integer getChildrenCount() {
        return childrenCount;
    }

    public void setChildrenCount(Integer childrenCount) {
        this.childrenCount = childrenCount;
    }

    public BigDecimal getMonthlyIncome() {
        return monthlyIncome;
    }

    public void setMonthlyIncome(BigDecimal monthlyIncome) {
        this.monthlyIncome = monthlyIncome;
    }

    public BigDecimal getMonthlyExpenses() {
        return monthlyExpenses;
    }

    public void setMonthlyExpenses(BigDecimal monthlyExpenses) {
        this.monthlyExpenses = monthlyExpenses;
    }

    public BigDecimal getMonthlySavings() {
        return monthlySavings;
    }

    public void setMonthlySavings(BigDecimal monthlySavings) {
        this.monthlySavings = monthlySavings;
    }

    public BigDecimal getSpouseIncome() {
        return spouseIncome;
    }

    public void setSpouseIncome(BigDecimal spouseIncome) {
        this.spouseIncome = spouseIncome;
    }

    public Long getSpouseAge() {
        return spouseAge;
    }

    public void setSpouseAge(Long spouseAge) {
        this.spouseAge = spouseAge;
    }

    public String getRiskAppetite() {
        return riskAppetite;
    }

    public void setRiskAppetite(String riskAppetite) {
        this.riskAppetite = riskAppetite;
    }

    public String getInvestmentExperience() {
        return investmentExperience;
    }

    public void setInvestmentExperience(String investmentExperience) {
        this.investmentExperience = investmentExperience;
    }

    public Boolean getExistingLifeTerm() {
        return existingLifeTerm;
    }

    public void setExistingLifeTerm(Boolean existingLifeTerm) {
        this.existingLifeTerm = existingLifeTerm;
    }

    public Boolean getExistingHealth() {
        return existingHealth;
    }

    public void setExistingHealth(Boolean existingHealth) {
        this.existingHealth = existingHealth;
    }

    public Boolean getExistingCritical() {
        return existingCritical;
    }

    public void setExistingCritical(Boolean existingCritical) {
        this.existingCritical = existingCritical;
    }

    public Boolean getExistingPersonal() {
        return existingPersonal;
    }

    public void setExistingPersonal(Boolean existingPersonal) {
        this.existingPersonal = existingPersonal;
    }

    public BigDecimal getExistingLifeTermCover() {
        return existingLifeTermCover;
    }

    public void setExistingLifeTermCover(BigDecimal existingLifeTermCover) {
        this.existingLifeTermCover = existingLifeTermCover;
    }

    public BigDecimal getExistingHealthCover() {
        return existingHealthCover;
    }

    public void setExistingHealthCover(BigDecimal existingHealthCover) {
        this.existingHealthCover = existingHealthCover;
    }

    public BigDecimal getExistingCriticalCover() {
        return existingCriticalCover;
    }

    public void setExistingCriticalCover(BigDecimal existingCriticalCover) {
        this.existingCriticalCover = existingCriticalCover;
    }

    public BigDecimal getExistingPersonalCover() {
        return existingPersonalCover;
    }

    public void setExistingPersonalCover(BigDecimal existingPersonalCover) {
        this.existingPersonalCover = existingPersonalCover;
    }

    public BigDecimal getEducation1Inflation() {
        return education1Inflation;
    }

    public void setEducation1Inflation(BigDecimal education1Inflation) {
        this.education1Inflation = education1Inflation;
    }

    public BigDecimal getEducation1LumpsumReturn() {
        return education1LumpsumReturn;
    }

    public void setEducation1LumpsumReturn(BigDecimal education1LumpsumReturn) {
        this.education1LumpsumReturn = education1LumpsumReturn;
    }

    public BigDecimal getEducation1SipReturn() {
        return education1SipReturn;
    }

    public void setEducation1SipReturn(BigDecimal education1SipReturn) {
        this.education1SipReturn = education1SipReturn;
    }

    public Long getEducation1TargetAge() {
        return education1TargetAge;
    }

    public void setEducation1TargetAge(Long education1TargetAge) {
        this.education1TargetAge = education1TargetAge;
    }

    public BigDecimal getMarriage1Inflation() {
        return marriage1Inflation;
    }

    public void setMarriage1Inflation(BigDecimal marriage1Inflation) {
        this.marriage1Inflation = marriage1Inflation;
    }

    public BigDecimal getMarriage1LumpsumReturn() {
        return marriage1LumpsumReturn;
    }

    public void setMarriage1LumpsumReturn(BigDecimal marriage1LumpsumReturn) {
        this.marriage1LumpsumReturn = marriage1LumpsumReturn;
    }

    public BigDecimal getMarriage1SipReturn() {
        return marriage1SipReturn;
    }

    public void setMarriage1SipReturn(BigDecimal marriage1SipReturn) {
        this.marriage1SipReturn = marriage1SipReturn;
    }

    public Long getMarriage1TargetAge() {
        return marriage1TargetAge;
    }

    public void setMarriage1TargetAge(Long marriage1TargetAge) {
        this.marriage1TargetAge = marriage1TargetAge;
    }

    public BigDecimal getRetirementInflation() {
        return retirementInflation;
    }

    public void setRetirementInflation(BigDecimal retirementInflation) {
        this.retirementInflation = retirementInflation;
    }

    public BigDecimal getRetirementPreReturn() {
        return retirementPreReturn;
    }

    public void setRetirementPreReturn(BigDecimal retirementPreReturn) {
        this.retirementPreReturn = retirementPreReturn;
    }

    public BigDecimal getRetirementPostReturn() {
        return retirementPostReturn;
    }

    public void setRetirementPostReturn(BigDecimal retirementPostReturn) {
        this.retirementPostReturn = retirementPostReturn;
    }

    public BigDecimal getWealthInflation() {
        return wealthInflation;
    }

    public void setWealthInflation(BigDecimal wealthInflation) {
        this.wealthInflation = wealthInflation;
    }

    public BigDecimal getWealthLumpsumReturn() {
        return wealthLumpsumReturn;
    }

    public void setWealthLumpsumReturn(BigDecimal wealthLumpsumReturn) {
        this.wealthLumpsumReturn = wealthLumpsumReturn;
    }

    public BigDecimal getWealthSipReturn() {
        return wealthSipReturn;
    }

    public void setWealthSipReturn(BigDecimal wealthSipReturn) {
        this.wealthSipReturn = wealthSipReturn;
    }

    public BigDecimal getGenericGoalInflation() {
        return genericGoalInflation;
    }

    public void setGenericGoalInflation(BigDecimal genericGoalInflation) {
        this.genericGoalInflation = genericGoalInflation;
    }

    public BigDecimal getGenericGoalLumpsumReturn() {
        return genericGoalLumpsumReturn;
    }

    public void setGenericGoalLumpsumReturn(BigDecimal genericGoalLumpsumReturn) {
        this.genericGoalLumpsumReturn = genericGoalLumpsumReturn;
    }

    public BigDecimal getGenericGoalSipReturn() {
        return genericGoalSipReturn;
    }

    public void setGenericGoalSipReturn(BigDecimal genericGoalSipReturn) {
        this.genericGoalSipReturn = genericGoalSipReturn;
    }

    public Long getScoreValue() {
        return scoreValue;
    }

    public void setScoreValue(Long scoreValue) {
        this.scoreValue = scoreValue;
    }

    public String getScoreLabel() {
        return scoreLabel;
    }

    public void setScoreLabel(String scoreLabel) {
        this.scoreLabel = scoreLabel;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRequestType() {
        return requestType;
    }

    public void setRequestType(String requestType) {
        this.requestType = requestType;
    }

    public String getCalculationEngine() {
        return calculationEngine;
    }

    public void setCalculationEngine(String calculationEngine) {
        this.calculationEngine = calculationEngine;
    }

    public Integer getCalculationStatusCode() {
        return calculationStatusCode;
    }

    public void setCalculationStatusCode(Integer calculationStatusCode) {
        this.calculationStatusCode = calculationStatusCode;
    }

    public String getCalculationErrorCode() {
        return calculationErrorCode;
    }

    public void setCalculationErrorCode(String calculationErrorCode) {
        this.calculationErrorCode = calculationErrorCode;
    }

    public String getCalculationErrorMessage() {
        return calculationErrorMessage;
    }

    public void setCalculationErrorMessage(String calculationErrorMessage) {
        this.calculationErrorMessage = calculationErrorMessage;
    }

    public String getFailedModule() {
        return failedModule;
    }

    public void setFailedModule(String failedModule) {
        this.failedModule = failedModule;
    }

    public String getCalculationEngineVersion() {
        return calculationEngineVersion;
    }

    public void setCalculationEngineVersion(String calculationEngineVersion) {
        this.calculationEngineVersion = calculationEngineVersion;
    }

    public String getAssumptionVersion() {
        return assumptionVersion;
    }

    public void setAssumptionVersion(String assumptionVersion) {
        this.assumptionVersion = assumptionVersion;
    }

    public String getResponseSchemaVersion() {
        return responseSchemaVersion;
    }

    public void setResponseSchemaVersion(String responseSchemaVersion) {
        this.responseSchemaVersion = responseSchemaVersion;
    }

    public String getPdfStatus() {
        return pdfStatus;
    }

    public void setPdfStatus(String pdfStatus) {
        this.pdfStatus = pdfStatus;
    }

    public String getStorageStatus() {
        return storageStatus;
    }

    public void setStorageStatus(String storageStatus) {
        this.storageStatus = storageStatus;
    }

    public String getReportPdfUrl() {
        return reportPdfUrl;
    }

    public void setReportPdfUrl(String reportPdfUrl) {
        this.reportPdfUrl = reportPdfUrl;
    }

    public String getReportPdfPath() {
        return reportPdfPath;
    }

    public void setReportPdfPath(String reportPdfPath) {
        this.reportPdfPath = reportPdfPath;
    }

    public String getChildrenJson() {
        return childrenJson;
    }

    public void setChildrenJson(String childrenJson) {
        this.childrenJson = childrenJson;
    }

    public String getSelectedGoalsJson() {
        return selectedGoalsJson;
    }

    public void setSelectedGoalsJson(String selectedGoalsJson) {
        this.selectedGoalsJson = selectedGoalsJson;
    }

    public String getRequestPayload() {
        return requestPayload;
    }

    public void setRequestPayload(String requestPayload) {
        this.requestPayload = requestPayload;
    }

    public String getCalculationPayload() {
        return calculationPayload;
    }

    public void setCalculationPayload(String calculationPayload) {
        this.calculationPayload = calculationPayload;
    }

    public String getResponsePayload() {
        return responsePayload;
    }

    public void setResponsePayload(String responsePayload) {
        this.responsePayload = responsePayload;
    }

    public String getCommonRecommendationsTitle() {
        return commonRecommendationsTitle;
    }

    public void setCommonRecommendationsTitle(String commonRecommendationsTitle) {
        this.commonRecommendationsTitle = commonRecommendationsTitle;
    }

    public String getCommonRecommendationsSubtitle() {
        return commonRecommendationsSubtitle;
    }

    public void setCommonRecommendationsSubtitle(String commonRecommendationsSubtitle) {
        this.commonRecommendationsSubtitle = commonRecommendationsSubtitle;
    }

    public String getCommonRecommendations() {
        return commonRecommendations;
    }

    public void setCommonRecommendations(String commonRecommendations) {
        this.commonRecommendations = commonRecommendations;
    }

    public String getPriorityRoadmap() {
        return priorityRoadmap;
    }

    public void setPriorityRoadmap(String priorityRoadmap) {
        this.priorityRoadmap = priorityRoadmap;
    }

    public String getCompanyContact() {
        return companyContact;
    }

    public void setCompanyContact(String companyContact) {
        this.companyContact = companyContact;
    }

    public String getCustomer() {
        return customer;
    }

    public void setCustomer(String customer) {
        this.customer = customer;
    }

    public String getInsuranceInvestment() {
        return insuranceInvestment;
    }

    public void setInsuranceInvestment(String insuranceInvestment) {
        this.insuranceInvestment = insuranceInvestment;
    }

    public String getEmailStatus() {
        return emailStatus;
    }

    public void setEmailStatus(String emailStatus) {
        this.emailStatus = emailStatus;
    }

    public String getDatabaseStatus() {
        return databaseStatus;
    }

    public void setDatabaseStatus(String databaseStatus) {
        this.databaseStatus = databaseStatus;
    }

    public Instant getGeneratedAt() {
        return generatedAt;
    }

    public void setGeneratedAt(Instant generatedAt) {
        this.generatedAt = generatedAt;
    }

    public Boolean getGoalTypeEngine() {
        return goalTypeEngine;
    }

    public void setGoalTypeEngine(Boolean goalTypeEngine) {
        this.goalTypeEngine = goalTypeEngine;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
