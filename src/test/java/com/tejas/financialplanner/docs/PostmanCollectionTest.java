package com.tejas.financialplanner.docs;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.service.planning.TestRequests;
import com.tejas.financialplanner.service.planning.RequestNormalizer;
import com.tejas.financialplanner.service.planning.RequestParser;
import com.tejas.financialplanner.validation.RequestValidator;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Keeps docs/postman and the Word documents in step with the code: every validation request must fail
 * with exactly the message its Postman test expects, and every request meant to
 * succeed must pass validation. Uses the same fixed date as the other tests.
 */
class PostmanCollectionTest {

    private static final Path COLLECTION = Path.of("docs/postman/Tejas_Financial_Planner.postman_collection.json");
    private static final Pattern EXPECTED = Pattern.compile("^const expected = (\".*\");$");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final ReportRequests REQUESTS = new ReportRequests(
            new RequestParser(TestRequests.MAPPER, TestRequests.CLOCK), new RequestNormalizer(),
            new RequestValidator(TestRequests.CLOCK));

    record Case(String name, String body, String expectedMessage) {
        @Override
        public String toString() {
            return name;
        }
    }

    static Stream<Case> validationCases() throws IOException {
        return casesUnder("Validation (every rule)").stream();
    }

    static Stream<Case> successCases() throws IOException {
        List<Case> cases = new ArrayList<>(casesUnder("Tejas Financial Planner APIs"));
        cases.addAll(casesUnder("More examples"));
        // Planner requests only: GET requests and the test-email body are not planner requests.
        return cases.stream().filter(c -> c.body().contains("selected_goals_json"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validationCases")
    void validationRequestFailsWithTheDocumentedMessage(Case c) {
        assertThat(c.expectedMessage()).as("Postman test for %s has no expected message", c.name()).isNotNull();
        assertThatThrownBy(() -> REQUESTS.read(c.body().getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ReportRequests.InvalidRequestException.class)
                .hasMessage(c.expectedMessage());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("successCases")
    void exampleRequestsPassValidation(Case c) {
        assertThatCode(() -> REQUESTS.read(c.body().getBytes(StandardCharsets.UTF_8))).doesNotThrowAnyException();
    }

    @Test
    void validationDocumentListsEveryMessage() throws IOException {
        String doc = wordDocumentXml(Path.of("docs/Tejas_Financial_Planner_Validation.docx"));
        validationCases().forEach(c -> assertThat(doc).as(c.name()).contains(xmlText(c.expectedMessage())));
    }

    @Test
    void apiDocumentNamesEveryEndpoint() throws IOException {
        String doc = wordDocumentXml(Path.of("docs/Tejas_Financial_Planner_API.docx"));
        assertThat(doc).contains("/api/tejas-financial-planner/report-json", "/api/tejas-financial-planner/report-pdf-direct",
                "/api/tejas-financial-planner/report", "/api/tejas-financial-planner/reports",
                "/api/tejas-financial-planner/smtp-status", "/api/tejas-financial-planner/test-email",
                "/api/tejas-financial-planner/local/report-pdf", "/tejas-financial-planner/health");
    }

    /** The main text of a .docx (word/document.xml). */
    private static String wordDocumentXml(Path docx) throws IOException {
        try (ZipFile zip = new ZipFile(docx.toFile())) {
            ZipEntry entry = zip.getEntry("word/document.xml");
            assertThat(entry).as("%s has no word/document.xml", docx).isNotNull();
            try (InputStream in = zip.getInputStream(entry)) {
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
    }

    /** How the generator escapes text inside a Word text element. */
    private static String xmlText(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    @Test
    void collectionCoversEnoughRules() throws IOException {
        assertThat(validationCases().count()).isGreaterThanOrEqualTo(90);
    }

    private static List<Case> casesUnder(String folderName) throws IOException {
        JsonNode root = MAPPER.readTree(COLLECTION.toFile());
        List<Case> cases = new ArrayList<>();
        for (JsonNode folder : root.get("item")) {
            if (folderName.equals(folder.get("name").asText())) {
                collect(folder, cases);
            }
        }
        assertThat(cases).as("folder %s", folderName).isNotEmpty();
        return cases;
    }

    private static void collect(JsonNode node, List<Case> cases) throws IOException {
        if (node.has("item")) {
            for (JsonNode child : node.get("item")) {
                collect(child, cases);
            }
            return;
        }
        JsonNode body = node.path("request").path("body").path("raw");
        cases.add(new Case(node.get("name").asText(), body.asText(""), expectedMessage(node)));
    }

    private static String expectedMessage(JsonNode item) throws IOException {
        for (JsonNode event : item.path("event")) {
            for (JsonNode line : event.path("script").path("exec")) {
                Matcher matcher = EXPECTED.matcher(line.asText());
                if (matcher.matches()) {
                    return MAPPER.readValue(matcher.group(1), String.class);
                }
            }
        }
        return null;
    }
}
