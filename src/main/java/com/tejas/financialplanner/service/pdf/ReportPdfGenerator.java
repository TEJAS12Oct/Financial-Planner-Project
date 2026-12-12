package com.tejas.financialplanner.service.pdf;

import com.tejas.financialplanner.exception.PdfGenerationException;
import static com.tejas.financialplanner.service.pdf.PdfText.asList;
import static com.tejas.financialplanner.service.pdf.PdfText.asMap;
import static com.tejas.financialplanner.service.pdf.PdfText.firstValue;
import static com.tejas.financialplanner.service.pdf.PdfText.safe;
import static com.tejas.financialplanner.service.pdf.PdfText.valueOr;

import com.tejas.financialplanner.config.TejasProperties;
import com.tejas.financialplanner.service.pdf.PdfCanvas.Align;
import com.tejas.financialplanner.service.planning.FinancialScore;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;

/**
 * Renders the Tejas financial-plan PDF from a stored {@code /report-json}
 * response. Pages: cover, summary, one per goal,
 * recommendations, insurance and investment, disclaimer.
 */
@Component
public class ReportPdfGenerator {

    private static final String BLANK = "-";
    private static final String GOAL_TYPE = "Goal Type";
    private static final String GOAL_NAME = "Goal Name";
    private static final int[] ACCENT = {185, 76, 39};
    private static final int[] ORANGE = {189, 76, 35};
    private static final int[] BLUE = {35, 104, 185};
    private static final int[] AMBER = {245, 180, 0};
    private static final int[] GREY = {220, 220, 220};
    private static final String DISCLAIMER = "This report is generated for educational and advisory purposes based on "
            + "the information provided by the user. It should not be treated as guaranteed investment return, legal "
            + "advice, tax advice, or a final financial product recommendation.\nMarket-linked investments are "
            + "subject to market risks. Insurance and investment suitability may vary based on underwriting, financial "
            + "condition, risk profile, product terms, and regulatory guidelines. Please consult a qualified financial "
            + "advisor before making any investment or insurance decision.";

    private final ObjectMapper mapper;
    private final byte[] logo;
    private final byte[] reportIcon;
    private final byte[] regularFont;
    private final byte[] boldFont;

    public ReportPdfGenerator(ObjectMapper mapper, ResourceLoader resources, TejasProperties properties)
            throws IOException {
        this.mapper = mapper;
        this.logo = read(resources, properties.brand().logoPath());
        this.reportIcon = read(resources, "classpath:brand/financial-report-icon.png");
        this.regularFont = read(resources, "classpath:fonts/HKGrotesk-Regular.ttf");
        this.boldFont = read(resources, "classpath:fonts/HKGrotesk-Bold.ttf");
    }

    private static byte[] read(ResourceLoader resources, String location) throws IOException {
        try (InputStream in = resources.getResource(location).getInputStream()) {
            return in.readAllBytes();
        }
    }

    /** Renders the PDF for a {@code /report-json} response body. */
    public byte[] generate(byte[] responsePayload) {
        if (responsePayload == null || responsePayload.length == 0) {
            throw new PdfGenerationException("pdf generation: response payload is empty", null);
        }
        Map<String, Object> root;
        try {
            root = mapper.readValue(responsePayload, new TypeReference<>() { });
        } catch (IOException e) {
            throw new PdfGenerationException("pdf generation: response payload is not valid JSON", e);
        }
        Map<String, Object> data = asMap(root == null ? null : root.get("data"));
        if (data.isEmpty()) {
            throw new PdfGenerationException("pdf generation: response payload does not contain data", null);
        }
        try {
            return render(data);
        } catch (IOException e) {
            throw new PdfGenerationException("pdf generation: render failed", e);
        }
    }

    private byte[] render(Map<String, Object> data) throws IOException {
        List<Map<String, Object>> reports = asList(data.get("reports")).stream()
                .map(PdfText::asMap).filter(m -> !m.isEmpty()).toList();
        boolean hasRecommendations = !asList(data.get("common_recommendations")).isEmpty();
        boolean hasInsurance = !asMap(data.get("insurance_investment")).isEmpty();
        int total = 2 + reports.size() + (hasRecommendations ? 1 : 0) + (hasInsurance ? 1 : 0) + 1;

        try (PDDocument document = new PDDocument()) {
            PDDocumentInformation info = document.getDocumentInformation();
            info.setTitle("AI Financial Plan Report");
            info.setAuthor("Tejas Financial Planner");
            PDFont regular = PDType0Font.load(document, new java.io.ByteArrayInputStream(regularFont));
            PDFont bold = PDType0Font.load(document, new java.io.ByteArrayInputStream(boldFont));
            try (PdfCanvas p = new PdfCanvas(document, regular, bold)) {
                int page = 0;
                cover(p, data, ++page, total);
                summary(p, data, ++page, total);
                for (Map<String, Object> report : reports) {
                    goalPage(p, report, ++page, total);
                }
                if (hasRecommendations) {
                    recommendations(p, data, ++page, total);
                }
                if (hasInsurance) {
                    insurance(p, data, ++page, total);
                }
                disclaimer(p, ++page, total);
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            return out.toByteArray();
        }
    }

    // ---- page frame ----

    private void newPage(PdfCanvas p, int pageNo, int total) throws IOException {
        p.addPage();
        p.setFillColor(255, 255, 255);
        p.fillRect(0, 0, PdfCanvas.PAGE_WIDTH, PdfCanvas.PAGE_HEIGHT);
        p.image(logo, "logo", 170, 10, 20, 0);
        p.setDrawColor(232, 232, 232);
        p.setLineWidth(0.2f);
        p.line(18, 284.5f, 192, 284.5f);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 7);
        p.setXY(18, 286.5f);
        p.cell(174, 4, "Page " + pageNo + " of " + total, Align.CENTER, false);
    }

    private static void banner(PdfCanvas p, String title, String subtitle) throws IOException {
        p.setFillColor(143, 59, 26);
        p.fillRect(0, 22, PdfCanvas.PAGE_WIDTH, 30);
        p.setXY(18, 27);
        p.setTextColor(255, 255, 255);
        float size = "Summary".equalsIgnoreCase(title.trim()) ? 26 : titleSize(title);
        p.setFont(true, size);
        p.cell(174, 10, safe(title), Align.LEFT, true);
        if (!subtitle.isBlank()) {
            p.setX(18);
            p.setFont(false, 14);
            p.cell(174, 6, safe(subtitle), Align.LEFT, false);
        }
    }

    static float titleSize(String title) {
        int length = title.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
        if (length > 58) {
            return 16;
        }
        if (length > 45) {
            return 18;
        }
        return length > 34 ? 20 : 22;
    }

    private static void sectionTitle(PdfCanvas p, float x, float y, String title, float size) throws IOException {
        p.setXY(x, y);
        color(p, ACCENT);
        p.setFont(true, size);
        p.cell(174, 7, safe(title), Align.LEFT, true);
    }

    private static void color(PdfCanvas p, int[] rgb) {
        p.setTextColor(rgb[0], rgb[1], rgb[2]);
    }

    // ---- pages ----

    private void cover(PdfCanvas p, Map<String, Object> d, int pageNo, int total) throws IOException {
        newPage(p, pageNo, total);
        gradient(p, 0, 22, PdfCanvas.PAGE_WIDTH, 40);
        p.setXY(18, 28);
        p.setTextColor(255, 255, 255);
        p.setFont(true, 20);
        p.cell(174, 10, "Individual Financial Planning Report", Align.LEFT, true);
        p.setX(18);
        p.setFont(false, 14);
        p.cell(174, 8, "Full financial report generated through AI report", Align.LEFT, false);
        p.image(reportIcon, "report-icon", 164, 26, 25, 0);

        Map<String, Object> customer = asMap(d.get("customer"));
        Map<String, Object> score = asMap(d.get("score"));
        p.setXY(18, 45);
        p.setTextColor(255, 255, 255);
        p.setFont(false, 12.5f);
        p.cell(115, 6, "Generated on " + safe(PdfText.generatedAtIst(d.get("generated_at"))), Align.LEFT, false);

        String greeting = "Hi " + safe(valueOr(customer.get("full_name"), "Customer")) + ",";
        String ready = "your goal based Financial Plan is ready.";
        float contentWidth = 174;
        p.setXY(18, 66);
        p.setFont(true, 16);
        float greetingWidth = p.stringWidth(greeting);
        p.setFont(false, 14);
        float readyWidth = p.stringWidth(" " + ready);
        if (greetingWidth + readyWidth <= contentWidth) {
            p.setFont(true, 16);
            color(p, ACCENT);
            p.cell(greetingWidth, 7, greeting, Align.LEFT, false);
            p.setFont(false, 14);
            p.setTextColor(0, 0, 0);
            p.cell(contentWidth - greetingWidth, 7, " " + ready, Align.LEFT, true);
        } else {
            p.setFont(true, 16);
            color(p, ACCENT);
            p.multiCell(contentWidth, 7, greeting, Align.LEFT);
            p.setX(18);
            p.setFont(false, 14);
            p.setTextColor(0, 0, 0);
            p.multiCell(contentWidth, 7, ready, Align.LEFT);
        }
        p.setXY(18, p.getY() + 1.5f);
        p.setFont(false, 12);
        p.setTextColor(0, 0, 0);
        p.multiCell(contentWidth, 5.5f, "The report is organised by Instant Goals, Short Term Goals and Long Term "
                + "Goals for a more professional advisory journey.", Align.LEFT);
        float dividerY = p.getY() + 3;
        p.setDrawColor(220, 220, 220);
        p.line(18, dividerY, 192, dividerY);

        float labelY = dividerY + 4.5f;
        float valueY = labelY + 6;
        String[] labels = {"Contact Number", "Age", "Financial Score", "Financial Status"};
        String[] values = {
            valueOr(customer.get("contact"), BLANK),
            valueOr(customer.get("age"), BLANK) + " Years",
            valueOr(score.get("value"), BLANK) + "/100",
            FinancialScore.label(PdfText.scoreAsInt(score.get("value")))};
        float column = contentWidth / 4;
        for (int i = 0; i < labels.length; i++) {
            float x = 18 + i * column;
            p.setXY(x, labelY);
            p.setTextColor(0, 0, 0);
            p.setFont(true, 12);
            p.cell(column - 2, 5, labels[i], Align.LEFT, false);
            if (i == labels.length - 1) {
                float labelWidth = p.stringWidth(labels[i]);
                p.setFont(false, 12);
                float valueWidth = p.stringWidth(safe(values[i]));
                p.setXY(x + (labelWidth - valueWidth) / 2, valueY);
                p.cell(valueWidth, 5, safe(values[i]), Align.LEFT, false);
            } else {
                p.setFont(false, 12);
                p.setXY(x, valueY);
                p.cell(column - 1, 5, safe(values[i]), Align.LEFT, false);
            }
        }
        double[] cashflow = PdfText.cashflow(d);
        donut(p, 105, 166, 42, cashflow[0], cashflow[1], cashflow[2]);
    }

    private void summary(PdfCanvas p, Map<String, Object> d, int pageNo, int total) throws IOException {
        newPage(p, pageNo, total);
        banner(p, "Summary", "Overview of selected goal types and current cash flow");
        sectionTitle(p, 18, 61, "Current Position", 21);
        bullets(p, PdfText.summaryPointsWithRemainingFunds(d), 22, 72, 166, 13, 6.8f);
    }

    private void goalPage(PdfCanvas p, Map<String, Object> r, int pageNo, int total) throws IOException {
        newPage(p, pageNo, total);
        Map<String, Object> summary = asMap(r.get("summary"));
        String goalType = valueOr(r.get("sub_title"), "Selected Goal").trim();
        String goalName = valueOr(firstValue(summary, GOAL_NAME, "goal_name", "goalName"), goalType).trim();
        String category = valueOr(firstValue(summary, GOAL_TYPE, "goal_type", "goalType"), "")
                .trim().toLowerCase(Locale.ROOT);

        String bannerTitle;
        String bannerGoal;
        String bannerCategory = "";
        if (category.contains("instant")) {
            bannerTitle = "Instant Goal";
            bannerGoal = withPurchase(goalName);
            bannerCategory = "Instant Goals";
        } else if (category.contains("short")) {
            bannerTitle = "Short Term Goal";
            bannerGoal = goalName;
            bannerCategory = "Short Term Goals";
        } else if (category.contains("long")) {
            bannerTitle = "Long Term Goal";
            bannerGoal = goalName;
            bannerCategory = "Long Term Goals";
        } else {
            bannerTitle = PdfText.trimSuffix(goalType, " Planning") + " Financial Planning Report";
            bannerGoal = goalType;
        }
        banner(p, bannerTitle, "Goal Name : " + bannerGoal);
        if (!bannerCategory.isEmpty()) {
            p.setXY(18, 51);
            p.setTextColor(255, 255, 255);
            p.setFont(false, 12);
            p.cell(174, 6, "Goal Category : " + bannerCategory, Align.LEFT, false);
        }

        sectionTitle(p, 18, 56, "Goal Summary", 18);
        String summaryGoalName = valueOr(firstValue(summary, GOAL_NAME, "goal_name", "goalName"), BLANK);
        if (category.contains("instant") && !BLANK.equals(summaryGoalName)) {
            summaryGoalName = withPurchase(summaryGoalName);
        }
        String[] labels = {"Goal Category", GOAL_NAME, "Target Amount", "Target Horizon"};
        String[] values = {
            valueOr(firstValue(summary, GOAL_TYPE, "goal_type", "goalType"), BLANK),
            summaryGoalName,
            valueOr(firstValue(summary, "Target Amount / Today's Cost", "TargetAmount", "target_amount",
                    "targetAmount"), BLANK),
            valueOr(firstValue(summary, "Target Horizon", "target_horizon", "targetHorizon"), BLANK)};
        float[] rowY = {64, 72, 80, 88};
        for (int i = 0; i < labels.length; i++) {
            p.setXY(18, rowY[i]);
            p.setTextColor(0, 0, 0);
            p.setFont(false, 12);
            p.cell(88, 6.5f, labels[i], Align.LEFT, false);
            rightValue(p, 112, rowY[i], 80, 6.5f, values[i], 12);
            p.setDrawColor(232, 232, 232);
            p.line(18, rowY[i] + 5.5f, 192, rowY[i] + 5.5f);
        }

        List<Object> rows = asList(r.get("table"));
        float tableBottom = rows.isEmpty() ? 132 : goalTable(p, asMap(rows.get(0)));
        float offset = Math.max(tableBottom - 132, 0);
        Map<String, Object> feasibility = asMap(r.get("feasibility"));
        p.setXY(18, 138 + offset);
        color(p, ACCENT);
        p.setFont(true, 18);
        String analysisTitle = safe(valueOr(feasibility.get("title"), "Goal Planning & Income Gap Analysis"))
                .replace("AI Feasibility & Income Gap Analysis", "Goal Planning & Income Gap Analysis");
        p.cell(174, 7, analysisTitle.toUpperCase(Locale.ROOT), Align.LEFT, true);

        p.setXY(18, 146 + offset);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 12);
        String note = valueOr(firstValue(feasibility, "Tejas Advisory Note", "AI Advisory Note", "ai_advisory_note",
                "advisory_note"), BLANK);
        String noteLower = note.toLowerCase(Locale.ROOT);
        if (noteLower.contains("current monthly savings are sufficient")) {
            note = "Congratulations! Your current monthly savings are sufficient to achieve this goal within the "
                    + "selected timeline. Maintain your current savings plan to stay on track toward your goal.";
        }
        p.multiCell(174, 6, "Tejas Advisory Note: " + safe(note), Align.LEFT);

        float y = p.getY() + 4;
        if (!hideFeasibilityRows(summary, r, feasibility, note)) {
            String[][] fields = {
                {"Selected Timeline", "selected_timeline"},
                {"Current Monthly Savings", "current_monthly_savings"},
                {"Achievable Timeline With Current Savings", "achievable_timeline_with_savings"},
                {"Extra Time Required", "extra_time_required"},
                {"Required Monthly Income To Keep Same Timeline", "required_monthly_income"}};
            for (String[] field : fields) {
                pair(p, 18, y, 174, field[0], valueOr(firstValue(feasibility, field), BLANK));
                y += 10;
            }
        }

        Map<String, Object> assumptions = asMap(r.get("assumptions"));
        float titleY = y + 6;
        p.setXY(18, titleY);
        color(p, ACCENT);
        p.setFont(true, 17);
        p.cell(174, 7, "Assumptions", Align.LEFT, true);
        y = titleY + 12;
        String[][] assumptionFields = {
            {"Expected Return", "expected_return"},
            {"Inflation Used", "inflation_used"},
            {"Planning Style", "planning_style"}};
        for (String[] field : assumptionFields) {
            pair(p, 18, y, 174, field[0], valueOr(firstValue(assumptions, field), BLANK));
            y += 10;
        }
    }

    /** Feasibility rows are hidden when the savings already cover the goal. */
    static boolean hideFeasibilityRows(Map<String, Object> summary, Map<String, Object> report,
                                       Map<String, Object> feasibility, String displayedNote) {
        String goalType = valueOr(firstValue(summary, GOAL_TYPE, "goal_type", "goalType"),
                valueOr(firstValue(report, "type", "goal_type", "goalType"), "")).trim().toLowerCase(Locale.ROOT);
        String shown = displayedNote.trim().toLowerCase(Locale.ROOT);
        boolean instantCovered = goalType.contains("instant")
                && shown.contains("current monthly savings are sufficient") && shown.contains("selected timeline");
        String note = valueOr(firstValue(feasibility, "Tejas Advisory Note", "AI Advisory Note", "ai_advisory_note",
                "advisory_note"), "").trim().toLowerCase(Locale.ROOT);
        String extra = valueOr(firstValue(feasibility, "Extra Time Required", "extra_time_required"), "")
                .trim().toLowerCase(Locale.ROOT);
        boolean savingsSufficient = note.contains("sufficient") && note.contains("selected timeline");
        boolean noExtraTime = List.of("no extra time required", "no extra time", "0", "0 months", "0 years")
                .contains(extra);
        return (savingsSufficient && noExtraTime) || instantCovered;
    }

    private void recommendations(PdfCanvas p, Map<String, Object> d, int pageNo, int total) throws IOException {
        newPage(p, pageNo, total);
        banner(p, "Tejas Priority Recommendations", "Common action points for all selected financial goals");
        p.setXY(18, 62);
        color(p, ACCENT);
        p.setFont(true, 17);
        p.cell(174, 8, "Advisor Action Plan", Align.LEFT, true);
        bullets(p, asList(d.get("common_recommendations")), 22, 75, 166, 14, 7.2f);
    }

    private void insurance(PdfCanvas p, Map<String, Object> d, int pageNo, int total) throws IOException {
        newPage(p, pageNo, total);
        banner(p, "Tejas Recommended Investment", "Common action points for all selected financial goals");
        Map<String, Object> ii = asMap(d.get("insurance_investment"));
        p.setXY(18, 53);
        color(p, ACCENT);
        p.setFont(true, 18);
        p.cell(174, 7, "Family & Cashflow Interpretation", Align.LEFT, true);
        bullets(p, asList(ii.get("interpretation")), 22, 61, 166, 11, 5.8f);

        float protectionY = Math.max(p.getY() + 4, 94);
        sectionTitle(p, 18, protectionY, "Protection Gap Summary", 18);
        Map<String, Object> gap = asMap(ii.get("gap_summary"));
        float y = protectionY + 8;
        for (String label : List.of("Total Recommended Cover", "Total Existing Cover", "Total Protection Gap",
                "Gap Status")) {
            protectionRow(p, 18, y, 174, label, valueOr(gap.get(label), BLANK));
            y += 7;
        }

        float investmentTitleY = y + 4;
        sectionTitle(p, 18, investmentTitleY, "Tejas Recommended Investments Allocation", 18);
        p.setXY(18, investmentTitleY + 8);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 12);
        p.cell(174, 5, "Goal type based monthly surplus allocation", Align.LEFT, false);
        List<Object> rows = asList(ii.get("investment_rows"));
        float tableY = investmentTitleY + 16;
        investmentTable(p, rows, 18, tableY);

        float assetTitleY = tableY + 14 + rows.size() * 13f + 7;
        p.setXY(18, assetTitleY);
        color(p, ACCENT);
        p.setFont(true, 18);
        p.cell(174, 7, "Suggested Asset Allocation", Align.LEFT, true);
        Map<String, Object> allocation = asMap(ii.get("asset_allocation"));
        y = assetTitleY + 9;
        for (String key : List.of("Equity", "Debt", "Gold / Alternatives")) {
            pair(p, 18, y, 174, key, valueOr(allocation.get(key), BLANK));
            y += 8;
        }
    }

    private void disclaimer(PdfCanvas p, int pageNo, int total) throws IOException {
        newPage(p, pageNo, total);
        banner(p, "Email Confirmation", "");
        sectionTitle(p, 18, 58, "Disclaimer", 21);
        p.setXY(18, 70);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 12);
        p.multiCell(174, 5.5f, DISCLAIMER, Align.LEFT);
        p.setXY(18, 140);
        color(p, ACCENT);
        p.setFont(true, 21);
        p.cell(174, 10, "All The Best, Thank You for Choosing Tejas!", Align.LEFT, true);
    }

    // ---- building blocks ----

    private static float goalTable(PdfCanvas p, Map<String, Object> row) throws IOException {
        boolean instant = valueOr(firstValue(row, GOAL_TYPE, "goal_type", "goalType"), "")
                .toLowerCase(Locale.ROOT).contains("instant");
        String[] headers = {"Goal", GOAL_TYPE, "Years / Months Left", "Future Corpus Needed",
            "Monthly Saving / SIP Required", "Lumpsum Needed Today"};
        String[][] keys = {
            {"Goal", "goal"},
            {GOAL_TYPE, "goal_type", "goalType"},
            {"Years / Months Left", "years_months_left"},
            {"Future Corpus Needed", "future_corpus_needed"},
            {"Monthly Saving / SIP Required", "monthly_saving_required"},
            {"Lumpsum Needed Today", "lumpsum_needed_today"}};
        float[] widths = {29, 29, 29, 29, 30, 28};
        float y = 98;
        float headerH = instant ? 24 : 18;
        float rowH = instant ? 20 : 16;
        String goal = valueOr(firstValue(row, "Goal", "goal"), BLANK).trim().toLowerCase(Locale.ROOT);
        if (goal.equals("higher education") || goal.equals("home purchase / home upgrade")) {
            rowH = 24;
        }
        p.setFillColor(255, 255, 255);
        p.fillRect(18, y, 174, headerH + rowH + 1);
        float x = 18;
        for (int i = 0; i < headers.length; i++) {
            p.setFillColor(ORANGE[0], ORANGE[1], ORANGE[2]);
            p.setTextColor(255, 255, 255);
            tableCell(p, x, y, widths[i], headerH, headers[i], true, 12, true);
            x += widths[i];
        }
        x = 18;
        for (int i = 0; i < headers.length; i++) {
            p.setTextColor(0, 0, 0);
            tableCell(p, x, y + headerH, widths[i], rowH, valueOr(firstValue(row, keys[i]), BLANK), false, 12,
                    false);
            x += widths[i];
        }
        return y + headerH + rowH;
    }

    private static void investmentTable(PdfCanvas p, List<Object> rows, float x0, float y0) throws IOException {
        String[] headers = {"Investment Bucket", "Suggested Product Type", "Monthly Allocation", "Purpose"};
        float[] widths = {44, 54, 43, 33};
        float x = x0;
        for (int i = 0; i < headers.length; i++) {
            p.setFillColor(ORANGE[0], ORANGE[1], ORANGE[2]);
            p.setTextColor(255, 255, 255);
            tableCell(p, x, y0, widths[i], 14, headers[i], true, 12, true);
            x += widths[i];
        }
        float y = y0 + 14;
        for (Object value : rows) {
            Map<String, Object> row = asMap(value);
            x = x0;
            for (int i = 0; i < headers.length; i++) {
                p.setTextColor(0, 0, 0);
                tableCell(p, x, y, widths[i], 13, valueOr(row.get(headers[i]), BLANK), false, 11, false);
                x += widths[i];
            }
            y += 13;
        }
    }

    private static void tableCell(PdfCanvas p, float x, float y, float w, float h, String text, boolean fill,
                                  float size, boolean bold) throws IOException {
        p.setDrawColor(0, 0, 0);
        p.setLineWidth(0.2f);
        if (fill) {
            p.fillRect(x, y, w, h);
        }
        p.strokeRect(x, y, w, h);
        p.setXY(x + 2, y + 2);
        p.setFont(bold, size);
        p.multiCell(w - 4, 4, safe(text), Align.LEFT);
    }

    private static void pair(PdfCanvas p, float x, float y, float w, String key, String value) throws IOException {
        p.setDrawColor(224, 224, 224);
        p.line(x, y + 8.5f, x + w, y + 8.5f);
        p.setXY(x, y);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 11);
        p.cell(w * 0.58f, 8, safe(key), Align.LEFT, false);
        rightValue(p, x + w * 0.58f, y, w * 0.42f, 8, value, 11);
    }

    private static void rightValue(PdfCanvas p, float x, float y, float w, float h, String value, float size)
            throws IOException {
        p.setXY(x, y);
        p.setTextColor(0, 0, 0);
        p.setFont(false, size);
        p.cell(w, h, safe(value), Align.RIGHT, false);
    }

    private static void protectionRow(PdfCanvas p, float x, float y, float w, String label, String value)
            throws IOException {
        p.setXY(x, y);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 11);
        p.cell(w * 0.62f, 8, safe(label), Align.LEFT, false);
        p.setXY(x + w * 0.62f, y);
        p.cell(w * 0.38f, 8, safe(value), Align.RIGHT, false);
        p.setDrawColor(224, 224, 224);
        p.setLineWidth(0.2f);
        p.line(x, y + 8, x + w, y + 8);
    }

    private static void bullets(PdfCanvas p, List<Object> values, float x, float y, float w, float size,
                                float lineHeight) throws IOException {
        p.setTextColor(0, 0, 0);
        p.setFont(false, size);
        float top = y;
        for (Object value : values) {
            String text = safe(PdfText.text(value)).trim();
            if (text.isEmpty()) {
                continue;
            }
            p.setFillColor(25, 25, 25);
            p.fillRect(x, top + 1.7f, 1.3f, 1.3f);
            p.setXY(x + 4, top);
            p.multiCell(w - 4, lineHeight, text, Align.LEFT);
            top = p.getY() + 0.7f;
        }
    }

    private static void gradient(PdfCanvas p, float x, float y, float width, float height) throws IOException {
        // Left #A34A10 to right #652E0A.
        int steps = 200;
        float step = width / steps;
        for (int i = 0; i < steps; i++) {
            float ratio = (float) i / (steps - 1);
            p.setFillColor((int) (163 + (101 - 163) * ratio), (int) (74 + (46 - 74) * ratio),
                    (int) (16 + (10 - 16) * ratio));
            p.fillRect(x + i * step, y, step + 0.2f, height);
        }
    }

    private static void donut(PdfCanvas p, float cx, float cy, float radius, double incomeIn, double expensesIn,
                              double savingsIn) throws IOException {
        double[] parts = PdfText.donutParts(incomeIn, expensesIn, savingsIn);
        double income = parts[0];
        double expenses = parts[1];
        double savings = parts[2];
        double remaining = parts[3];
        double totalShare = expenses + savings + remaining;
        double expensesEnd = -90 + 360 * expenses / totalShare;
        double savingsEnd = expensesEnd + 360 * savings / totalShare;
        sector(p, cx, cy, radius, -90, expensesEnd, BLUE);
        sector(p, cx, cy, radius, expensesEnd, savingsEnd, AMBER);
        if (remaining > 0) {
            sector(p, cx, cy, radius, savingsEnd, 270, GREY);
        }
        p.setFillColor(255, 255, 255);
        p.fillCircle(cx, cy, radius * 0.60f);
        List<Double> separators = new ArrayList<>(List.of(-90.0, expensesEnd));
        if (remaining > 0) {
            separators.add(savingsEnd);
        }
        p.setDrawColor(255, 255, 255);
        p.setLineWidth(2.2f);
        for (double angle : separators) {
            double rad = Math.toRadians(angle);
            p.line((float) (cx + radius * 0.57 * Math.cos(rad)), (float) (cy + radius * 0.57 * Math.sin(rad)),
                    (float) (cx + radius * 1.02 * Math.cos(rad)), (float) (cy + radius * 1.02 * Math.sin(rad)));
        }
        p.setLineWidth(0.2f);
        p.setTextColor(0, 0, 0);
        p.setFont(false, 12);
        p.setXY(cx - 30, cy - 8);
        p.cell(60, 6, "Monthly Income", Align.CENTER, true);
        p.setFont(false, 18);
        p.setX(cx - 30);
        p.cell(60, 9, PdfText.indianAmount(income), Align.CENTER, true);

        float legendY = cy + radius + 15;
        Object[][] legend = {
            {cx - 78, "Monthly Expenses", expenses, BLUE},
            {cx - 20, "Monthly Savings", savings, AMBER},
            {cx + 38, "Remaining Funds", remaining, GREY}};
        for (Object[] item : legend) {
            float x = (float) item[0];
            int[] rgb = (int[]) item[3];
            p.setFillColor(rgb[0], rgb[1], rgb[2]);
            p.fillRect(x, legendY, 8, 7);
            p.setXY(x + 11, legendY - 1);
            p.setFont(false, 14);
            p.cell(48, 7, (String) item[1], Align.LEFT, true);
            p.setX(x + 11);
            p.cell(48, 7, "Rs. " + PdfText.indianAmount((double) item[2]), Align.LEFT, true);
        }
    }

    private static void sector(PdfCanvas p, float cx, float cy, float radius, double start, double end, int[] rgb)
            throws IOException {
        List<float[]> points = new ArrayList<>();
        points.add(new float[] {cx, cy});
        int steps = (int) Math.max(12, Math.abs(end - start) / 3);
        for (int i = 0; i <= steps; i++) {
            double rad = Math.toRadians(start + (end - start) * i / steps);
            points.add(new float[] {(float) (cx + radius * Math.cos(rad)), (float) (cy + radius * Math.sin(rad))});
        }
        p.setFillColor(rgb[0], rgb[1], rgb[2]);
        p.fillPolygon(points);
    }

    private static String withPurchase(String name) {
        String trimmed = name.trim();
        return trimmed.toLowerCase(Locale.ROOT).endsWith(" purchase") ? trimmed : trimmed + " Purchase";
    }
}
