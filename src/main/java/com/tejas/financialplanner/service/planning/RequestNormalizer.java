package com.tejas.financialplanner.service.planning;

import com.tejas.financialplanner.dto.request.ChildDetail;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.GoalFlow;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import static com.tejas.financialplanner.util.TextHelper.lowerTrim;
import static com.tejas.financialplanner.util.TextHelper.trim;

import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Trims and canonicalises a request in place. */
@Component
public class RequestNormalizer {

    public void normalize(FinancialPlannerRequest request) {
        request.set(RequestField.GOAL_SELECTION_MODE,
                GoalFlow.normalizeMode(request.get(RequestField.GOAL_SELECTION_MODE)));
        trimField(request, RequestField.FULL_NAME);
        trimField(request, RequestField.CONTACT);
        request.set(RequestField.EMAIL, lowerTrim(request.get(RequestField.EMAIL)));
        trimField(request, RequestField.DOB);
        trimField(request, RequestField.SPOUSE_DOB);
        trimField(request, RequestField.CHILD_NAME);
        trimField(request, RequestField.CHILD_DOB);

        mergeChildAliases(request);
        List<ChildDetail> trimmed = new ArrayList<>();
        for (ChildDetail child : request.children()) {
            trimmed.add(new ChildDetail(child.index(), trim(child.name()), trim(child.dob()), child.age()));
        }
        request.setChildren(trimmed);

        trimField(request, RequestField.CITY);
        request.set(RequestField.MARITAL_STATUS, lowerTrim(request.get(RequestField.MARITAL_STATUS)));
        request.set(RequestField.RISK_APPETITE, lowerTrim(request.get(RequestField.RISK_APPETITE)));
        request.set(RequestField.INVESTMENT_EXPERIENCE,
                canonicalExperience(request.get(RequestField.INVESTMENT_EXPERIENCE)));

        List<SelectedGoal> goals = new ArrayList<>();
        for (SelectedGoal goal : request.selectedGoals()) {
            goals.add(goal.withKeyLabelType(trim(goal.key()), trim(goal.label()), lowerTrim(goal.type())));
        }
        request.setSelectedGoals(goals);

        GoalFlow.applyFamilyDefaults(request);
    }

    /**
     * Copies the legacy child_name/child_dob into child 1 where child 1 has
     * no value of its own. Also used by validation for requests built in code.
     */
    public static void mergeChildAliases(FinancialPlannerRequest request) {
        String aliasName = trim(request.get(RequestField.CHILD_NAME));
        String aliasDob = trim(request.get(RequestField.CHILD_DOB));
        if (aliasName.isEmpty() && aliasDob.isEmpty()) {
            return;
        }
        List<ChildDetail> children = new ArrayList<>(request.children());
        for (int i = 0; i < children.size(); i++) {
            ChildDetail child = children.get(i);
            if (child.index() == 1) {
                children.set(i, new ChildDetail(1,
                        trim(child.name()).isEmpty() ? aliasName : child.name(),
                        trim(child.dob()).isEmpty() ? aliasDob : child.dob(),
                        child.age()));
                request.setChildren(children);
                return;
            }
        }
        children.add(new ChildDetail(1, aliasName, aliasDob, 0));
        request.setChildren(children);
    }

    private static String canonicalExperience(String value) {
        return switch (lowerTrim(value)) {
            case "beginner" -> "Beginner";
            case "intermediate" -> "Intermediate";
            case "advance", "advanced" -> "Advance";
            default -> trim(value);
        };
    }

    private static void trimField(FinancialPlannerRequest request, RequestField field) {
        request.set(field, trim(request.get(field)));
    }
}
