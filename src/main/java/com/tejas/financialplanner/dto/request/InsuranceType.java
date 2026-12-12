package com.tejas.financialplanner.dto.request;

/** The four existing-insurance selections and their cover-amount fields. */
public enum InsuranceType {
    LIFE_TERM("existing_life_term", RequestField.EXISTING_LIFE_TERM_COVER),
    HEALTH("existing_health", RequestField.EXISTING_HEALTH_COVER),
    CRITICAL("existing_critical", RequestField.EXISTING_CRITICAL_COVER),
    PERSONAL("existing_personal", RequestField.EXISTING_PERSONAL_COVER);

    private final String flagName;
    private final RequestField coverField;

    InsuranceType(String flagName, RequestField coverField) {
        this.flagName = flagName;
        this.coverField = coverField;
    }

    /** JSON name of the yes/no selection, for example {@code existing_health}. */
    public String flagName() {
        return flagName;
    }

    public RequestField coverField() {
        return coverField;
    }
}
