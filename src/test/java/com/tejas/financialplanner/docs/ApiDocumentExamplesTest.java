package com.tejas.financialplanner.docs;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.util.DefaultIndenter;
import com.fasterxml.jackson.core.util.DefaultPrettyPrinter;
import com.fasterxml.jackson.core.util.Separators;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.tejas.financialplanner.service.planning.TestRequests;
import com.tejas.financialplanner.service.planning.PlanningEngine;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.service.planning.RequestNormalizer;
import com.tejas.financialplanner.service.planning.RequestParser;
import com.tejas.financialplanner.validation.RequestValidator;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.mapper.StructuredReportMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/**
 * The request and response printed in the API Word document are real: the
 * request passes validation and the response is what the engine returns for it
 * (on the tests' fixed date). Run with -Ddocs.regenerate=true to rewrite the
 * stored response after an intended engine change, then rebuild the documents.
 */
class ApiDocumentExamplesTest {

    private static final Path REQUEST = Path.of("tools/docs/examples/report-request.json");
    private static final Path RESPONSE = Path.of("tools/docs/examples/report-json-response.json");
    private static final DefaultIndenter INDENT = new DefaultIndenter("  ", "\n");
    private static final ObjectWriter PRETTY = new ObjectMapper().writer(new DefaultPrettyPrinter()
            .withSeparators(Separators.createDefaultInstance()
                    .withObjectFieldValueSpacing(Separators.Spacing.AFTER))
            .withObjectIndenter(INDENT)
            .withArrayIndenter(INDENT));

    @Test
    void documentedRequestProducesTheDocumentedResponse() throws Exception {
        ReportRequests requests = new ReportRequests(new RequestParser(TestRequests.MAPPER, TestRequests.CLOCK),
                new RequestNormalizer(), new RequestValidator(TestRequests.CLOCK));
        FinancialPlannerRequest request = requests.read(Files.readAllBytes(REQUEST));
        assertThat(request.selectedGoals()).hasSize(14);

        String actual = PRETTY.writeValueAsString(StructuredReportMapper.toStructured(
                new PlanningEngine(TestRequests.CLOCK).calculate(request))) + "\n";
        if (Boolean.getBoolean("docs.regenerate")) {
            Files.writeString(RESPONSE, actual, StandardCharsets.UTF_8);
        }
        assertThat(RESPONSE).as("run with -Ddocs.regenerate=true to create it").exists();
        assertThat(Files.readString(RESPONSE, StandardCharsets.UTF_8)).isEqualTo(actual);
    }
}
