package com.tejas.financialplanner.dto.request;

/**
 * The text fields of a financial planner request, by JSON name.
 *
 * <p>Fields marked {@code numeric} accept either a JSON number or a string
 * (the legacy-compatible API); numbers are converted to text. All values are
 * kept as text and parsed where
 * they are used, so validation messages match.
 *
 * <p>Personal data: FULL_NAME, CONTACT, EMAIL, DOB, CITY, SPOUSE_DOB,
 * CHILD_NAME and CHILD_DOB hold PII and must never be logged.
 */
public enum RequestField {
    GOAL_SELECTION_MODE("goal_selection_mode", false),
    FULL_NAME("full_name", false),
    CONTACT("contact", false),
    EMAIL("email", false),
    DOB("dob", false),
    CITY("city", false),
    MARITAL_STATUS("marital_status", false),
    DEPENDENTS("dependents", true),
    CHILDREN_COUNT("children_count", true),
    MONTHLY_INCOME("monthly_income", true),
    MONTHLY_EXPENSES("monthly_expenses", true),
    MONTHLY_SAVINGS("monthly_savings", true),
    SPOUSE_INCOME("spouse_income", true),
    SPOUSE_DOB("spouse_dob", false),
    CHILD_NAME("child_name", false),
    CHILD_DOB("child_dob", false),
    RISK_APPETITE("risk_appetite", false),
    INVESTMENT_EXPERIENCE("investment_experience", false),
    EXISTING_LIFE_TERM_COVER("existing_life_term_cover", true),
    EXISTING_HEALTH_COVER("existing_health_cover", true),
    EXISTING_CRITICAL_COVER("existing_critical_cover", true),
    EXISTING_PERSONAL_COVER("existing_personal_cover", true),
    EDUCATION_1_INFLATION("education_1_inflation", true),
    EDUCATION_1_LUMPSUM_RETURN("education_1_lumpsum_return", true),
    EDUCATION_1_SIP_RETURN("education_1_sip_return", true),
    EDUCATION_1_TARGET_AGE("education_1_target_age", true),
    MARRIAGE_1_INFLATION("marriage_1_inflation", true),
    MARRIAGE_1_LUMPSUM_RETURN("marriage_1_lumpsum_return", true),
    MARRIAGE_1_SIP_RETURN("marriage_1_sip_return", true),
    MARRIAGE_1_TARGET_AGE("marriage_1_target_age", true),
    RETIREMENT_INFLATION("retirement_inflation", true),
    RETIREMENT_PRE_RETURN("retirement_pre_return", true),
    RETIREMENT_POST_RETURN("retirement_post_return", true),
    WEALTH_INFLATION("wealth_inflation", true),
    WEALTH_LUMPSUM_RETURN("wealth_lumpsum_return", true),
    WEALTH_SIP_RETURN("wealth_sip_return", true),
    GENERIC_GOAL_INFLATION("generic_goal_inflation", true),
    GENERIC_GOAL_LUMPSUM_RETURN("generic_goal_lumpsum_return", true),
    GENERIC_GOAL_SIP_RETURN("generic_goal_sip_return", true);

    private final String jsonName;
    private final boolean numeric;

    RequestField(String jsonName, boolean numeric) {
        this.jsonName = jsonName;
        this.numeric = numeric;
    }

    public String jsonName() {
        return jsonName;
    }

    public boolean numeric() {
        return numeric;
    }
}
