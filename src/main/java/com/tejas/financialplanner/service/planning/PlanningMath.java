package com.tejas.financialplanner.service.planning;

import static com.tejas.financialplanner.dto.request.RequestField.*;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;

/**
 * Goal arithmetic: assumptions, future value, SIP and achievable months.
 * StrictMath is used so results are identical on every JVM.
 */
final class PlanningMath {

    /** Inflation, SIP return and lump-sum return, in percent per year. */
    record Assumptions(double inflation, double sipReturn, double lumpReturn) {
    }

    private static final Assumptions INSTANT = new Assumptions(6, 10, 10);
    private static final Assumptions SHORT = new Assumptions(6, 11, 11);
    private static final Assumptions LONG = new Assumptions(6, 12, 12);

    private PlanningMath() {
    }

    static boolean isLongType(String normalizedType) {
        return "long".equals(normalizedType) || "long-term".equals(normalizedType)
                || "long_term".equals(normalizedType);
    }

    /**
     * Tejas assumption matrix: instant 6/10/10, short 6/11/11, long 6/12/12.
     * Retirement and wealth goals use their own request values when positive.
     */
    static Assumptions assumptionsFor(FinancialPlannerRequest request, SelectedGoal goal) {
        String type = TextHelper.lowerTrim(goal.type());
        Assumptions base = SHORT;
        if ("instant".equals(type)) {
            base = INSTANT;
        } else if (isLongType(type)) {
            base = LONG;
        }
        return switch (TextHelper.lowerTrim(goal.key())) {
            case "retirement" -> new Assumptions(
                    firstPositive(NumberHelper.parseOrZero(request.get(RETIREMENT_INFLATION)), base.inflation()),
                    firstPositive(NumberHelper.parseOrZero(request.get(RETIREMENT_PRE_RETURN)), base.sipReturn()),
                    firstPositive(NumberHelper.parseOrZero(request.get(RETIREMENT_PRE_RETURN)), base.lumpReturn()));
            case "wealth" -> new Assumptions(
                    firstPositive(NumberHelper.parseOrZero(request.get(WEALTH_INFLATION)), base.inflation()),
                    firstPositive(NumberHelper.parseOrZero(request.get(WEALTH_SIP_RETURN)), base.sipReturn()),
                    firstPositive(NumberHelper.parseOrZero(request.get(WEALTH_LUMPSUM_RETURN)), base.lumpReturn()));
            default -> base;
        };
    }

    static int defaultMonths(String type) {
        String normalized = TextHelper.lowerTrim(type);
        if ("instant".equals(normalized)) {
            return 12;
        }
        return isLongType(normalized) ? 300 : 36;
    }

    /** Beginning-of-month SIP (annuity due): SIP = FV / [(((1+r)^N - 1) / r) * (1+r)]. */
    static double monthlySip(double futureValue, double annualReturn, int months) {
        if (months <= 0 || futureValue <= 0) {
            return 0;
        }
        double r = annualReturn / 1200;
        if (r == 0) {
            return futureValue / months;
        }
        double factor = ((StrictMath.pow(1 + r, months) - 1) / r) * (1 + r);
        if (factor <= 0 || Double.isNaN(factor) || Double.isInfinite(factor)) {
            return 0;
        }
        return futureValue / factor;
    }

    /** Inverse of {@link #monthlySip}: months needed to reach the value with a fixed payment. */
    static int monthsToReach(double futureValue, double annualReturn, double payment) {
        if (payment <= 0 || futureValue <= 0) {
            return 0;
        }
        double r = annualReturn / 1200;
        if (r == 0) {
            return (int) Math.ceil(futureValue / payment);
        }
        double inside = 1 + (futureValue * r) / (payment * (1 + r));
        if (inside <= 0) {
            return 0;
        }
        double n = StrictMath.log(inside) / StrictMath.log(1 + r);
        if (Double.isNaN(n) || Double.isInfinite(n)) {
            return 0;
        }
        return (int) Math.ceil(n);
    }

    static double firstPositive(double value, double fallback) {
        return value > 0 ? value : fallback;
    }

    /** a as a percentage of b; 0 when b is not positive. */
    static double ratio(double a, double b) {
        return b <= 0 ? 0 : a / b * 100;
    }
}
