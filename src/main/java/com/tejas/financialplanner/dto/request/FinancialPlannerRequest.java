package com.tejas.financialplanner.dto.request;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

/**
 * A parsed financial planner request.
 *
 * <p>Mutable on purpose: normalization updates it in place, and {@link #copy()} gives validation its own copy. Text fields are
 * stored by {@link RequestField}; a missing field reads as "".
 *
 * <p>Contains personal data; {@link #toString()} never prints field values.
 */
public final class FinancialPlannerRequest {

    /** Stored for an insurance selection sent as a JSON object or array. */
    public static final Object UNSUPPORTED_FLAG_VALUE = new Object() {
        @Override
        public String toString() {
            return "<unsupported>";
        }
    };

    private final EnumMap<RequestField, String> values = new EnumMap<>(RequestField.class);
    private final EnumMap<InsuranceType, Object> insuranceFlags = new EnumMap<>(InsuranceType.class);
    private List<SelectedGoal> selectedGoals = new ArrayList<>();
    private List<ChildDetail> children = new ArrayList<>();
    private String spouseAge = "";

    public String get(RequestField field) {
        return values.getOrDefault(field, "");
    }

    public void set(RequestField field, String value) {
        values.put(field, value == null ? "" : value);
    }

    /**
     * The raw insurance selection: null when absent, otherwise a Boolean,
     * Double, String or {@link #UNSUPPORTED_FLAG_VALUE}.
     */
    public Object insuranceFlag(InsuranceType type) {
        return insuranceFlags.get(type);
    }

    public void setInsuranceFlag(InsuranceType type, Object value) {
        if (value == null) {
            insuranceFlags.remove(type);
        } else {
            insuranceFlags.put(type, value);
        }
    }

    public List<SelectedGoal> selectedGoals() {
        return selectedGoals;
    }

    public void setSelectedGoals(List<SelectedGoal> goals) {
        this.selectedGoals = goals == null ? new ArrayList<>() : new ArrayList<>(goals);
    }

    public List<ChildDetail> children() {
        return children;
    }

    public void setChildren(List<ChildDetail> children) {
        this.children = children == null ? new ArrayList<>() : new ArrayList<>(children);
    }

    /** Spouse age derived from spouse_dob at parse time; never accepted from the client. */
    public String spouseAge() {
        return spouseAge;
    }

    public void setSpouseAge(String spouseAge) {
        this.spouseAge = spouseAge == null ? "" : spouseAge;
    }

    /** An independent copy, so validation can apply defaults without changing this request. */
    public FinancialPlannerRequest copy() {
        FinancialPlannerRequest copy = new FinancialPlannerRequest();
        copy.values.putAll(values);
        copy.insuranceFlags.putAll(insuranceFlags);
        copy.selectedGoals = new ArrayList<>(selectedGoals);
        copy.children = new ArrayList<>(children);
        copy.spouseAge = spouseAge;
        return copy;
    }

    @Override
    public String toString() {
        return "FinancialPlannerRequest[fields=" + values.keySet() + ", goals=" + selectedGoals.size()
                + ", children=" + children.size() + "]";
    }
}
