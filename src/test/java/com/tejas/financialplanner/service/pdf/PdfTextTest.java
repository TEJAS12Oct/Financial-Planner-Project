package com.tejas.financialplanner.service.pdf;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PdfTextTest {

    @ParameterizedTest
    @CsvSource({"0,0", "999,999", "1000,'1,000'", "123456,'1,23,456'", "12345678,'1,23,45,678'",
        "-150000,'-1,50,000'", "1234.6,'1,235'"})
    void formatsIndianGrouping(double value, String expected) {
        assertThat(PdfText.indianAmount(value)).isEqualTo(expected);
    }

    @Test
    void replacesGlyphsTheFontLacks() {
        assertThat(PdfText.safe("₹5 • a – b — c ’d’ “e”")).isEqualTo("Rs. 5 - a - b - c 'd' \"e\"");
    }

    @Test
    void readsValuesAsText() {
        assertThat(PdfText.text(null)).isEmpty();
        assertThat(PdfText.text(12.0)).isEqualTo("12");
        assertThat(PdfText.text(12.5f)).isEqualTo("12.5");
        assertThat(PdfText.valueOr("  ", "-")).isEqualTo("-");
        assertThat(PdfText.firstValue(Map.of("b", "x"), "a", "b")).isEqualTo("x");
        assertThat(PdfText.firstValue(Map.of("a", " "), "a")).isNull();
        assertThat(PdfText.asMap("no")).isEmpty();
        assertThat(PdfText.asList("no")).isEmpty();
        assertThat(PdfText.trimSuffix("Goal Planning", " Planning")).isEqualTo("Goal");
        assertThat(PdfText.trimSuffix("Goal", " Planning")).isEqualTo("Goal");
    }

    @Test
    void convertsGenerationTimeToIst() {
        assertThat(PdfText.generatedAtIst("2026-01-15T10:00:00Z")).isEqualTo("15/01/2026 03:30:00 PM IST");
        assertThat(PdfText.generatedAtIst(null)).isEqualTo("-");
        assertThat(PdfText.generatedAtIst("-")).isEqualTo("-");
        assertThat(PdfText.generatedAtIst("yesterday")).isEqualTo("yesterday");
    }

    @Test
    void scoresAndAmountsParseFromNumbersOrText() {
        assertThat(PdfText.scoreAsInt(71.6)).isEqualTo(72);
        assertThat(PdfText.scoreAsInt("64")).isEqualTo(64);
        assertThat(PdfText.scoreAsInt(null)).isZero();
        assertThat(PdfText.amount("Rs. 1,20,000")).isEqualTo(120000);
        assertThat(PdfText.amount("₹500")).isEqualTo(500);
        assertThat(PdfText.amount(7)).isEqualTo(7);
    }

    @Test
    void cashflowComesFromTheCustomerOrTheSummaryText() {
        assertThat(PdfText.cashflow(Map.of("customer", Map.of("monthly_income", 100, "monthly_expenses", 40,
                "monthly_savings", "Rs. 20")))).containsExactly(100, 40, 20);
        Map<String, Object> fromText = Map.of("summary", Map.of("points", List.of(
                "Monthly income is Rs. 90,000.", "Monthly expenses are Rs. 30,000 with savings of Rs. 10,000.",
                "Monthly expenses unknown")));
        assertThat(PdfText.cashflow(fromText)).containsExactly(90000, 30000, 10000);
    }

    @Test
    void remainingFundsAreAddedOnlyWhenMissing() {
        Map<String, Object> data = Map.of("customer", Map.of("monthly_income", 100000, "monthly_expenses", 50000,
                "monthly_savings", 20000), "summary", Map.of("points", List.of(
                "Monthly expenses are Rs. 50,000 and monthly savings are Rs. 20,000.",
                "Monthly expenses and monthly savings leave remaining funds of Rs. 30,000.", "Other point")));

        assertThat(PdfText.summaryPointsWithRemainingFunds(data)).containsExactly(
                "Monthly expenses are Rs. 50,000 and monthly savings are Rs. 20,000, and remaining funds are "
                        + "Rs. 30,000.",
                "Monthly expenses and monthly savings leave remaining funds of Rs. 30,000.", "Other point");
        assertThat(PdfText.summaryPointsWithRemainingFunds(Map.of())).isEmpty();
    }

    @Test
    void donutPartsFallBackSensibly() {
        assertThat(PdfText.donutParts(100, 40, 20)).containsExactly(100, 40, 20, 40);
        assertThat(PdfText.donutParts(0, 40, 20)).containsExactly(60, 40, 20, 0);
        assertThat(PdfText.donutParts(0, 0, 0)).containsExactly(1, 0, 0, 1);
        assertThat(PdfText.donutParts(100, -5, 150)).containsExactly(100, 0, 150, 0);
    }
}
