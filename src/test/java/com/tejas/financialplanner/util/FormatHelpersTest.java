package com.tejas.financialplanner.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Number, text and date helper results for known inputs. */
class FormatHelpersTest {

    @ParameterizedTest
    @CsvSource({"0,0", "1,1", "100000,100000", "999999,999999", "1000000,1e+06", "2500000,2.5e+06",
            "1e21,1e+21", "12.5,12.5", "0.0001,0.0001", "0.00001,1e-05", "-3,-3", "100000.5,100000.5",
            "123456789,1.23456789e+08", "10000000.25,1.000000025e+07", "-0.0,-0"})
    void formatDefaultGivesShortForm(double value, String expected) {
        assertThat(NumberHelper.formatDefault(value)).isEqualTo(expected);
    }

    /** Expected plain JSON text for each double. */
    @ParameterizedTest
    @CsvSource({"9520000,9520000", "19800000,19800000", "0,0", "-0.0,0", "1234.5,1234.5", "0.25,0.25",
            "100000.75,100000.75", "123456789012,123456789012", "-42,-42", "1e20,100000000000000000000"})
    void jsonNumberIsWrittenAsPlainNumber(double value, String expected) throws Exception {
        assertThat(new ObjectMapper().writeValueAsString(NumberHelper.jsonNumber(value))).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void jsonNumberRejectsValuesJsonCannotHold(double value) {
        assertThatThrownBy(() -> NumberHelper.jsonNumber(value))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("JSON numbers must be finite");
    }

    @ParameterizedTest
    @CsvSource({"1e+06,1000000", "+5,5", ".5,0.5", "5.,5", "-2.25,-2.25", "1E3,1000"})
    void parseFloatAcceptsDecimalForms(String text, double expected) {
        assertThat(NumberHelper.parseFloat(text)).hasValue(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" 5", "Inf", "NaN", "Infinity", "0x10", "1_000", "1.5d", "abc", "1e999", "--1", "."})
    void parseFloatRejectsInvalidAndNonFiniteInput(String text) {
        assertThat(NumberHelper.parseFloat(text)).isEmpty();
    }

    @Test
    void parseOrZeroTrimsAndDefaultsToZero() {
        assertThat(NumberHelper.parseOrZero(" 12.5 ")).isEqualTo(12.5);
        assertThat(NumberHelper.parseOrZero("abc")).isZero();
        assertThat(NumberHelper.parseOrZero(null)).isZero();
    }

    @Test
    void parseIntFollowsAtoi() {
        assertThat(NumberHelper.parseInt("+5")).hasValue(5);
        assertThat(NumberHelper.parseInt("007")).hasValue(7);
        assertThat(NumberHelper.parseInt("-0")).hasValue(0);
        assertThat(NumberHelper.parseInt("5.0")).isEmpty();
        assertThat(NumberHelper.parseInt("٣")).isEmpty();
        assertThat(NumberHelper.parseInt("99999999999999999999")).isEmpty();
        assertThat(NumberHelper.parseInt(null)).isEmpty();
        assertThat(NumberHelper.parseIntOrZero(" 12 ")).isEqualTo(12);
        assertThat(NumberHelper.parseIntOrZero("x")).isZero();
        assertThat(NumberHelper.parseIntOrZero(null)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"2.5,3", "-2.5,-3", "2.4999,2", "0.49999999999999994,0", "-0.5,-1", "7,7"})
    void roundGoesHalfAwayFromZero(double value, double expected) {
        assertThat(NumberHelper.round(value)).isEqualTo(expected);
    }

    @Test
    void roundLeavesNonFiniteValues() {
        assertThat(NumberHelper.round(Double.NaN)).isNaN();
        assertThat(NumberHelper.round(Double.POSITIVE_INFINITY)).isInfinite();
    }

    @Test
    void fixedRoundsExactBinaryValueHalfEven() {
        assertThat(NumberHelper.fixed(2.5, 0)).isEqualTo("2");
        assertThat(NumberHelper.fixed(1.005, 2)).isEqualTo("1.00");
        assertThat(NumberHelper.fixed(0.25, 1)).isEqualTo("0.2");
        assertThat(NumberHelper.fixed(66.66666, 1)).isEqualTo("66.7");
    }

    @ParameterizedTest
    @CsvSource({"0,₹0", "999,₹999", "1000,'₹1,000'", "100000,'₹1,00,000'", "12345678,'₹1,23,45,678'",
            "999.5,'₹1,000'", "-1500,'-₹1,500'", "-12,-₹12"})
    void formatInrUsesIndianGrouping(double value, String expected) {
        assertThat(NumberHelper.formatInr(value)).isEqualTo(expected);
    }

    @Test
    void parseDdMmYyyyIsStrict() {
        assertThat(DateHelper.parseDdMmYyyy("29/02/2024")).contains(LocalDate.of(2024, 2, 29));
        assertThat(DateHelper.parseDdMmYyyy("29/02/2023")).isEmpty();
        assertThat(DateHelper.parseDdMmYyyy("1/02/2024")).isEmpty();
        assertThat(DateHelper.parseDdMmYyyy("01/02/24")).isEmpty();
        assertThat(DateHelper.parseDdMmYyyy("01-02-2024")).isEmpty();
        assertThat(DateHelper.parseDdMmYyyy("32/01/2024")).isEmpty();
        assertThat(DateHelper.parseDdMmYyyy(null)).isEmpty();
    }

    @Test
    void ageUsesDayOfYearRule() {
        LocalDate birth = LocalDate.of(1990, 3, 15);
        assertThat(DateHelper.ageOn(birth, LocalDate.of(2026, 3, 15))).isEqualTo(36);
        assertThat(DateHelper.ageOn(birth, LocalDate.of(2026, 3, 14))).isEqualTo(35);
        // Leap-year quirk of the age rule: 1 March is day 61 in 2000 (leap) but day 60 in 2023.
        assertThat(DateHelper.ageOn(LocalDate.of(2000, 3, 1), LocalDate.of(2023, 3, 1))).isEqualTo(22);
    }

    @Test
    void trimRemovesUnicodeSpaces() {
        assertThat(TextHelper.trim("  a b \t\n")).isEqualTo("a b");
        assertThat(TextHelper.trim("　x ")).isEqualTo("x");
        assertThat(TextHelper.trim(null)).isEmpty();
        assertThat(TextHelper.trim("   ")).isEmpty();
        assertThat(TextHelper.isSpace('\u0085')).isTrue();
        assertThat(TextHelper.isSpace('a')).isFalse();
        assertThat(TextHelper.isSpace('​')).isFalse();
        assertThat(TextHelper.isSpace(' ')).isTrue();
        assertThat(TextHelper.isSpace(' ')).isTrue();
        assertThat(TextHelper.isSpace(' ')).isTrue();
    }

    @Test
    void textHelpers() {
        assertThat(TextHelper.lowerTrim("  MiXeD ")).isEqualTo("mixed");
        assertThat(TextHelper.isBlank(" ")).isTrue();
        assertThat(TextHelper.isBlank("x")).isFalse();
        assertThat(TextHelper.byteLength("पुणे")).isEqualTo(12);
        assertThat(TextHelper.byteLength(null)).isZero();
    }
}
