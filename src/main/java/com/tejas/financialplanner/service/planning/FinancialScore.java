package com.tejas.financialplanner.service.planning;

import static com.tejas.financialplanner.dto.request.RequestField.EXISTING_HEALTH_COVER;
import static com.tejas.financialplanner.dto.request.RequestField.EXISTING_LIFE_TERM_COVER;
import static com.tejas.financialplanner.dto.request.RequestField.INVESTMENT_EXPERIENCE;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.util.NumberHelper;
import java.util.Locale;

/** The 0-100 financial health score and its High/Average/Low label. */
public final class FinancialScore {

    private static final int HIGH_FROM = 75;
    private static final int AVERAGE_FROM = 50;

    private FinancialScore() {
    }

    /** 75-100 High, 50-74 Average, 0-49 Low. */
    public static String label(int score) {
        if (score >= HIGH_FROM) {
            return "High";
        }
        return score >= AVERAGE_FROM ? "Average" : "Low";
    }

    static int calculate(FinancialPlannerRequest request, double income, double expenses, double savings,
                         int feasibleGoals, int totalGoals, double insuranceGap) {
        double score = savingsRatioPoints(PlanningMath.ratio(savings, income))
                + expenseRatioPoints(PlanningMath.ratio(expenses, income))
                + reservePoints(savings, expenses)
                + protectionPoints(request, insuranceGap);
        if (totalGoals > 0) {
            score += 15 * (double) feasibleGoals / totalGoals;
        }
        score += experiencePoints(request.get(INVESTMENT_EXPERIENCE));
        if (score > 100) {
            score = 100;
        }
        return (int) NumberHelper.round(score);
    }

    private static double savingsRatioPoints(double savingsRatio) {
        if (savingsRatio >= 30) {
            return 25;
        }
        if (savingsRatio >= 20) {
            return 20;
        }
        return savingsRatio >= 10 ? 14 : 7;
    }

    private static double expenseRatioPoints(double expenseRatio) {
        if (expenseRatio <= 50) {
            return 15;
        }
        return expenseRatio <= 70 ? 10 : 5;
    }

    private static double reservePoints(double savings, double expenses) {
        if (savings >= expenses * 3) {
            return 15;
        }
        return savings > 0 ? 8 : 0;
    }

    private static double protectionPoints(FinancialPlannerRequest request, double insuranceGap) {
        if (insuranceGap == 0) {
            return 20;
        }
        double existing = NumberHelper.parseOrZero(request.get(EXISTING_LIFE_TERM_COVER))
                + NumberHelper.parseOrZero(request.get(EXISTING_HEALTH_COVER));
        return existing > 0 ? 10 : 4;
    }

    private static double experiencePoints(String experience) {
        return switch (experience == null ? "" : experience.toLowerCase(Locale.ROOT)) {
            case "advance", "advanced" -> 10;
            case "intermediate" -> 8;
            default -> 5;
        };
    }
}
