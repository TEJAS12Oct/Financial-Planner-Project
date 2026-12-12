package com.tejas.financialplanner.dto.request;

import static com.tejas.financialplanner.util.TextHelper.isBlank;
import static com.tejas.financialplanner.util.TextHelper.lowerTrim;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * The goal-selection flow (instant, short, long or explorer) that decides
 * which family and insurance rules apply.
 */
public final class GoalFlow {

    public static final String INSTANT = "instant";
    public static final String SHORT = "short";
    public static final String LONG = "long";
    public static final String EXPLORER = "explorer";
    public static final String CREATE_YOUR_OWN = "create_your_own";

    private GoalFlow() {
    }

    /** Normalizes goal_selection_mode: lower-case, '-' and ' ' become '_', explorer aliases map to create_your_own. */
    public static String normalizeMode(String mode) {
        String normalized = lowerTrim(mode).replace('-', '_').replace(' ', '_');
        return switch (normalized) {
            case "create_your_own", "create_your_own_goals", "custom", "explorer" -> CREATE_YOUR_OWN;
            default -> normalized;
        };
    }

    /**
     * An explicit goal_selection_mode wins over the goal types; older clients
     * without a mode get the flow inferred from the goals.
     */
    public static String effectiveFlow(FinancialPlannerRequest request) {
        return switch (normalizeMode(request.get(RequestField.GOAL_SELECTION_MODE))) {
            case CREATE_YOUR_OWN -> EXPLORER;
            case INSTANT -> INSTANT;
            case SHORT -> SHORT;
            case LONG -> LONG;
            default -> detectFlow(request.selectedGoals());
        };
    }

    public static String detectFlow(List<SelectedGoal> goals) {
        Set<String> types = new LinkedHashSet<>();
        for (SelectedGoal goal : goals) {
            String type = lowerTrim(goal.type());
            if (INSTANT.equals(type) || SHORT.equals(type) || LONG.equals(type)) {
                types.add(type);
            }
        }
        if (types.size() > 1) {
            return EXPLORER;
        }
        return types.isEmpty() ? "" : types.iterator().next();
    }

    /** Short and long flows treat an omitted dependents value as 0. */
    public static void applyFamilyDefaults(FinancialPlannerRequest request) {
        String flow = effectiveFlow(request);
        if ((SHORT.equals(flow) || LONG.equals(flow)) && isBlank(request.get(RequestField.DEPENDENTS))) {
            request.set(RequestField.DEPENDENTS, "0");
        }
    }
}
