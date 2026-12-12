package com.tejas.financialplanner.service.planning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.exception.RequestParseException;
import com.tejas.financialplanner.validation.RequestValidator;
import com.tejas.financialplanner.exception.ValidationException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Runs every synthetic request in engine_cases.json through the
 * parser, normalizer, validator and engine, and requires the same outcome:
 * the same error message, or the same response JSON.
 */
class GoldenMasterTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final JsonNode GOLDEN = load();
    private static final Clock CAPTURE_CLOCK = Clock.fixed(
            LocalDate.parse(GOLDEN.get("captured_at").asText()).atTime(12, 0)
                    .atZone(ZoneId.of("Asia/Kolkata")).toInstant(),
            ZoneId.of("Asia/Kolkata"));

    /** Numbers compare by value: 34320000 and 3.432E7 are equal. */
    private static final Comparator<JsonNode> SAME_VALUE = (a, b) -> {
        if (a.isNumber() && b.isNumber()) {
            return Double.compare(a.doubleValue(), b.doubleValue());
        }
        return a.equals(b) ? 0 : 1;
    };

    private final RequestParser parser = new RequestParser(MAPPER, CAPTURE_CLOCK);
    private final RequestNormalizer normalizer = new RequestNormalizer();
    private final RequestValidator validator = new RequestValidator(CAPTURE_CLOCK);
    private final PlanningEngine engine = new PlanningEngine(CAPTURE_CLOCK);

    private static JsonNode load() {
        try (InputStream in = GoldenMasterTest.class.getResourceAsStream("/golden/engine_cases.json")) {
            return MAPPER.readTree(in);
        } catch (IOException e) {
            throw new IllegalStateException("golden file missing", e);
        }
    }

    static Stream<Arguments> cases() {
        List<Arguments> cases = new ArrayList<>();
        GOLDEN.get("cases").forEach(c -> cases.add(Arguments.of(c.get("name").asText(), c)));
        return cases.stream();
    }

    @Test
    void goldenFileCoversValidAndInvalidRequests() {
        assertThat(GOLDEN.get("cases")).hasSizeGreaterThanOrEqualTo(20);
        long valid = 0;
        for (JsonNode c : GOLDEN.get("cases")) {
            if (!c.hasNonNull("validation_error") && !c.hasNonNull("unmarshal_error") && c.hasNonNull("response")) {
                valid++;
            }
        }
        assertThat(valid).isGreaterThanOrEqualTo(10);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void engineMatchesExpectedResults(String name, JsonNode golden) throws Exception {
        byte[] body = MAPPER.writeValueAsString(golden.get("request")).getBytes(StandardCharsets.UTF_8);

        if (golden.hasNonNull("unmarshal_error")) {
            assertThatThrownBy(() -> parser.parse(body))
                    .isInstanceOf(RequestParseException.class)
                    .hasMessage(golden.get("unmarshal_error").asText());
            return;
        }

        FinancialPlannerRequest request = parser.parse(body);
        normalizer.normalize(request);

        String expectedValidation = golden.path("validation_error").asText("");
        try {
            validator.validate(request);
            assertThat(expectedValidation).as("expected this request to be rejected").isEmpty();
        } catch (ValidationException e) {
            assertThat(e.getMessage()).isEqualTo(expectedValidation);
        }

        // The engine runs even after a validation error, as recorded in the expected results.
        if (golden.hasNonNull("engine_error")) {
            assertThatThrownBy(() -> engine.calculate(request))
                    .isInstanceOf(PlanningException.class)
                    .hasMessage(golden.get("engine_error").asText());
            return;
        }
        PlanningResponse response;
        try {
            response = engine.calculate(request);
        } catch (PlanningException e) {
            fail("expected a plan but the engine failed: " + e.getMessage());
            return;
        }
        ObjectNode actual = MAPPER.valueToTree(response);
        ((ObjectNode) actual.get("data")).put("generated_at", "");

        JsonNode expected = golden.get("response");
        assertThat(actual.equals(SAME_VALUE, expected))
                .as("response differs from expected:%nexpected %s%nactual   %s", expected, actual)
                .isTrue();
    }
}
