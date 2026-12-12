package com.tejas.financialplanner.service.pdf;

import com.tejas.financialplanner.exception.PdfGenerationException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.service.report.ReportFixtures;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;

/** Renders real PDFs from synthetic engine output and reads the text back. */
class ReportPdfGeneratorTest {

    private static final ObjectMapper MAPPER = ReportFixtures.MAPPER;
    private static ReportPdfGenerator generator;

    @BeforeAll
    static void setUp() throws Exception {
        generator = new ReportPdfGenerator(MAPPER, new DefaultResourceLoader(), TestSettings.properties());
    }

    @Test
    void rendersEveryPageForAFullPlan() throws Exception {
        PlanningResponse planning = ReportFixtures.planning(ReportFixtures.marriedRequest());
        int reports = planning.data().reports().size();
        boolean recommendations = !planning.data().commonRecommendations().isEmpty();
        boolean insurance = !planning.data().insuranceInvestment().isEmpty();
        int expectedPages = 2 + reports + (recommendations ? 1 : 0) + (insurance ? 1 : 0) + 1;

        byte[] pdf = generator.generate(ReportFixtures.structuredJson(planning));

        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        try (PDDocument document = Loader.loadPDF(pdf)) {
            assertThat(document.getNumberOfPages()).isEqualTo(expectedPages);
            assertThat(document.getDocumentInformation().getTitle()).isEqualTo("AI Financial Plan Report");
            String text = new PDFTextStripper().getText(document);
            assertThat(text).contains("Individual Financial Planning Report", "Generated on ", "Monthly Income",
                    "Contact Number", "Financial Score", "Current Position", "Goal Summary", "Assumptions",
                    "Disclaimer", "All The Best, Thank You for Choosing Tejas!",
                    "Page 1 of " + expectedPages, "Page " + expectedPages + " of " + expectedPages);
            assertThat(text).doesNotContain("₹");
            if (recommendations) {
                assertThat(text).contains("Advisor Action Plan");
            }
            if (insurance) {
                assertThat(text).contains("Protection Gap Summary", "Suggested Asset Allocation");
            }
        }
    }

    @Test
    void minimalPayloadRendersCoverSummaryAndDisclaimer() throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customer", Map.of("full_name", "A Very Long Synthetic Customer Name That Will Not Fit On One Line",
                "age", 30, "contact", "9000000000"));
        data.put("score", Map.of("value", 72));
        data.put("generated_at", "not-a-date");
        data.put("summary", Map.of("points", List.of("Your monthly income is Rs. 1,00,000.",
                "Your monthly expenses are Rs. 40,000 and monthly savings are Rs. 20,000.")));

        String text = render(data);

        assertThat(text).contains("Page 3 of 3", "not-a-date", "remaining funds are Rs. 40,000", "72/100");
    }

    @Test
    void goalPagesCoverEachGoalCategory() throws Exception {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("customer", Map.of("full_name", "Test", "monthly_income", 50000));
        data.put("reports", List.of(
                goal("Instant Goal", "Car", "Instant", "Your current monthly savings are sufficient to achieve "
                        + "this goal within the selected timeline.", "No extra time required"),
                goal("Short Term Goal", "Vacation", "Short Term", "Increase savings.", "6 months"),
                goal("Long Term Goal", "Retirement", "Long Term", "Start an SIP.", "2 years"),
                goal("Wealth Planning", "Wealth", "Other", "", ""),
                Map.of("sub_title", "Empty")));
        String text = render(data);

        assertThat(text).contains("Instant Goal", "Car Purchase", "Goal Category : Instant Goals",
                "Short Term Goal", "Long Term Goals", "Wealth Financial Planning Report", "Congratulations!",
                "Extra Time Required", "GOAL PLANNING & INCOME GAP ANALYSIS", "Page 8 of 8");
    }

    @Test
    void feasibilityRowsAreHiddenOnlyWhenSavingsCoverTheGoal() {
        Map<String, Object> covered = Map.of("Tejas Advisory Note", "Savings are sufficient for the selected "
                + "timeline", "Extra Time Required", "0 months");
        assertThat(ReportPdfGenerator.hideFeasibilityRows(Map.of(), Map.of(), covered, "x")).isTrue();
        assertThat(ReportPdfGenerator.hideFeasibilityRows(Map.of(), Map.of(), Map.of("extra_time_required",
                "3 months"), "x")).isFalse();
        assertThat(ReportPdfGenerator.hideFeasibilityRows(Map.of("goal_type", "Instant"), Map.of(), Map.of(),
                "Current monthly savings are sufficient within the selected timeline")).isTrue();
    }

    @Test
    void bannerTitleSizeShrinksWithLength() {
        assertThat(ReportPdfGenerator.titleSize("Short")).isEqualTo(22);
        assertThat(ReportPdfGenerator.titleSize("x".repeat(40))).isEqualTo(20);
        assertThat(ReportPdfGenerator.titleSize("x".repeat(50))).isEqualTo(18);
        assertThat(ReportPdfGenerator.titleSize("x".repeat(60))).isEqualTo(16);
    }

    @Test
    void rejectsPayloadsWithoutData() {
        assertThatThrownBy(() -> generator.generate(null)).isInstanceOf(PdfGenerationException.class)
                .hasMessage("pdf generation: response payload is empty");
        assertThatThrownBy(() -> generator.generate(new byte[0])).hasMessageContaining("empty");
        assertThatThrownBy(() -> generator.generate("{oops".getBytes())).hasMessageContaining("not valid JSON");
        assertThatThrownBy(() -> generator.generate("{}".getBytes())).hasMessageContaining("does not contain data");
        assertThatThrownBy(() -> generator.generate("null".getBytes())).hasMessageContaining("does not contain");
    }

    private static Map<String, Object> goal(String subTitle, String name, String type, String note, String extra) {
        Map<String, Object> goal = new LinkedHashMap<>();
        goal.put("sub_title", subTitle);
        goal.put("summary", Map.of("Goal Name", name, "Goal Type", type, "Target Amount", "Rs. 5,00,000",
                "Target Horizon", "3 Years"));
        goal.put("table", List.of(Map.of("Goal", "Higher Education", "Goal Type", type,
                "Future Corpus Needed", "Rs. 6,00,000")));
        goal.put("feasibility", Map.of("Tejas Advisory Note", note, "Extra Time Required", extra));
        goal.put("assumptions", Map.of("Expected Return", "12%"));
        return goal;
    }

    private static String render(Map<String, Object> data) throws Exception {
        byte[] pdf = generator.generate(MAPPER.writeValueAsBytes(Map.of("data", data)));
        try (PDDocument document = Loader.loadPDF(pdf)) {
            return new PDFTextStripper().getText(document);
        }
    }
}
