package com.tejas.financialplanner.service.planning;

import static com.tejas.financialplanner.dto.request.RequestField.*;
import static com.tejas.financialplanner.util.NumberHelper.formatInr;
import static com.tejas.financialplanner.util.NumberHelper.parseOrZero;

import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.dto.request.RequestField;
import com.tejas.financialplanner.util.NumberHelper;
import com.tejas.financialplanner.util.TextHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Insurance gap, asset allocation and family-cashflow wording. */
final class ProtectionAnalysis {

    static final String GAP_SUMMARY = "gap_summary";
    static final String GAP_VALUE = "gap_value";
    private static final String EQUITY = "Equity";
    private static final String DEBT = "Debt";
    private static final String GOLD = "Gold / Alternatives";

    /** Totals and rows for the insurance section. */
    record Insurance(Map<String, Object> gapSummary, List<Map<String, Object>> rows, double totalGap) {
    }

    private record Cover(String name, double recommended, RequestField existingField) {
    }

    private ProtectionAnalysis() {
    }

    static Insurance insurance(FinancialPlannerRequest request, double monthlyIncome) {
        double annual = monthlyIncome * 12;
        long dependents = NumberHelper.parseIntOrZero(request.get(DEPENDENTS));
        List<Cover> covers = List.of(
                new Cover("Life / Term Insurance", annual * (10 + (double) dependents), EXISTING_LIFE_TERM_COVER),
                new Cover("Health Insurance", Math.max(500000, annual * 0.5), EXISTING_HEALTH_COVER),
                new Cover("Critical Illness Insurance", Math.max(500000, annual), EXISTING_CRITICAL_COVER),
                new Cover("Personal Accident Insurance", Math.max(1000000, annual * 5), EXISTING_PERSONAL_COVER));

        List<Map<String, Object>> rows = new ArrayList<>();
        double totalRecommended = 0;
        double totalExisting = 0;
        for (Cover cover : covers) {
            double existing = parseOrZero(request.get(cover.existingField()));
            double gap = Math.max(cover.recommended() - existing, 0);
            Map<String, Object> row = new TreeMap<>();
            row.put("Insurance Type", cover.name());
            row.put("Recommended Cover", formatInr(cover.recommended()));
            row.put("Existing Cover", formatInr(existing));
            row.put("Protection Gap", formatInr(gap));
            row.put("Gap Status", gap > 0 ? "Gap Identified" : "Adequate");
            rows.add(row);
            totalRecommended += cover.recommended();
            totalExisting += existing;
        }
        double totalGap = Math.max(totalRecommended - totalExisting, 0);
        Map<String, Object> summary = new TreeMap<>();
        summary.put("Total Recommended Cover", formatInr(totalRecommended));
        summary.put("Total Existing Cover", formatInr(totalExisting));
        summary.put("Total Protection Gap", formatInr(totalGap));
        summary.put("Gap Status", totalGap > 0 ? "Action Required" : "Adequate");
        // Written as a plain number (9520000, not 9520000.0 or 9.52E6).
        summary.put(GAP_VALUE, NumberHelper.jsonNumber(totalGap));
        return new Insurance(summary, rows, totalGap);
    }

    static Map<String, Object> assetAllocation(String risk) {
        Map<String, Object> allocation = new TreeMap<>();
        switch (TextHelper.lowerTrim(risk)) {
            case "low" -> put(allocation, "30%", "60%");
            case "high" -> put(allocation, "75%", "15%");
            default -> put(allocation, "60%", "30%");
        }
        return allocation;
    }

    private static void put(Map<String, Object> allocation, String equity, String debt) {
        allocation.put(EQUITY, equity);
        allocation.put(DEBT, debt);
        allocation.put(GOLD, "10%");
    }

    static List<Map<String, Object>> investmentRows(double surplus, Map<String, Object> allocation) {
        String wealthMix = String.format("%s Equity, %s Debt, %s Gold",
                valueText(allocation, EQUITY), valueText(allocation, DEBT), valueText(allocation, GOLD));
        return List.of(
                investmentRow("Emergency Fund", "Liquid fund / Sweep FD", surplus * 0.20, "Safety and liquidity"),
                investmentRow("Goal SIP", "Diversified SIP portfolio", surplus * 0.50, "Goal funding"),
                investmentRow("Long-term Wealth SIP", wealthMix, surplus * 0.30, "Long-term wealth creation"));
    }

    private static Map<String, Object> investmentRow(String bucket, String product, double amount, String purpose) {
        Map<String, Object> row = new TreeMap<>();
        row.put("Investment Bucket", bucket);
        row.put("Suggested Product Type", product);
        row.put("Monthly Allocation", formatInr(amount));
        row.put("Purpose", purpose);
        return row;
    }

    static List<String> familyInterpretation(FinancialPlannerRequest request, double familyIncome,
                                             double investibleSurplus, Insurance insurance) {
        boolean married = "married".equalsIgnoreCase(TextHelper.trim(request.get(MARITAL_STATUS)));
        long children = NumberHelper.parseIntOrZero(request.get(CHILDREN_COUNT));
        long dependents = NumberHelper.parseIntOrZero(request.get(DEPENDENTS));
        long spouseAge = NumberHelper.parseIntOrZero(request.spouseAge());

        List<String> family = new ArrayList<>(List.of("Self"));
        long members = 1;
        if (married) {
            family.add("Spouse");
            members++;
        }
        if (children > 0) {
            family.add(children + " Child/Children");
            members += children;
        }
        if (dependents > 0) {
            family.add(dependents + " Dependent(s)");
            members += dependents;
        }

        Map<String, Object> gap = insurance.gapSummary();
        List<String> lines = new ArrayList<>(List.of(
                "Family definition considered: " + String.join(" + ", family) + ".",
                "Total members considered for protection planning: " + members + ".",
                "Total family monthly income considered: " + formatInr(familyIncome) + ".",
                "Total recommended insurance cover across protection areas: "
                        + valueText(gap, "Total Recommended Cover") + ".",
                "Total existing insurance cover entered by customer: " + valueText(gap, "Total Existing Cover") + ".",
                "Total Tejas identified protection gap: " + valueText(gap, "Total Protection Gap") + ".",
                "Monthly surplus considered for investment planning: " + formatInr(investibleSurplus) + ".",
                "Asset allocation is based on selected risk appetite: " + riskLabel(request.get(RISK_APPETITE)) + "."));
        if (married) {
            if (spouseAge > 0) {
                lines.add("Spouse age considered: " + spouseAge + " years.");
            }
            lines.add("Spouse monthly income considered: " + formatInr(parseOrZero(request.get(SPOUSE_INCOME))) + ".");
        }
        return lines;
    }

    /** First character upper-case, the rest lower-case. */
    private static String riskLabel(String risk) {
        String trimmed = TextHelper.trim(risk);
        if (trimmed.isEmpty()) {
            return "Not specified";
        }
        return trimmed.substring(0, 1).toUpperCase(Locale.ROOT) + trimmed.substring(1).toLowerCase(Locale.ROOT);
    }

    private static String valueText(Map<String, Object> map, String key) {
        Object value = map == null ? null : map.get(key);
        String text = value == null ? "" : TextHelper.trim(value.toString());
        return text.isEmpty() ? "-" : text;
    }
}
