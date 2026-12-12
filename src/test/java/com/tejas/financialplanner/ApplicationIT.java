package com.tejas.financialplanner;

import static org.assertj.core.api.Assertions.assertThat;

import com.tejas.financialplanner.entity.FinancialPlannerReport;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/**
 * Boots the whole application against a real PostgreSQL started by
 * Testcontainers and checks the schema Hibernate creates from the entities and the documentation routes.
 * Runs in the Maven integration-test phase and requires a running Docker daemon.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        // Synthetic test values only.
        "API_KEY=test-api-key",
        "REPORT_SIGNING_SECRET=test-signing-secret-0123456789abcdef",
        "TEJAS_SMTP_HOST=smtp.example.test",
        "TEJAS_SMTP_FROM_EMAIL=reports@example.com",
        "S3_REGION=ap-south-1",
        "S3_BUCKET_NAME=test-bucket",
        "PII_ENCRYPTION_KEY_ID=k2",
        "PII_ENCRYPTION_KEY=" + TestSettings.TEST_KEY})
@Testcontainers
class ApplicationIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private TestRestTemplate http;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private com.tejas.financialplanner.repository.ReportRepository reports;

    @Test
    void hibernateCreatesExactlyTheExpectedColumns() throws Exception {
        // schema_columns.csv lists the expected columns (table,column per line).
        List<String> expected;
        try (var in = getClass().getResourceAsStream("/golden/schema_columns.csv")) {
            expected = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).lines()
                    .filter(line -> !line.isBlank()).toList();
        }

        List<String> actual = new java.util.ArrayList<>();
        columns("financial_planner_reports").forEach(c -> actual.add("financial_planner_reports," + c));
        columns("financial_planner_selected_goals").forEach(c -> actual.add("financial_planner_selected_goals," + c));

        // Same names, no extra and none missing. Hibernate orders columns its own way, so order is not compared.
        assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void encryptedColumnsAreTextAndMarkedAsPiiAndOtherSummariesStayJsonb() {
        List<String> piiColumns = List.of("full_name", "contact", "email", "dob", "city", "children_json",
                "request_payload", "calculation_payload", "response_payload", "customer", "email_status");
        assertThat(piiColumns).allSatisfy(column -> {
            assertThat(dataType("financial_planner_reports", column)).as(column).isEqualTo("text");
            assertThat(columnComment("financial_planner_reports", column)).as(column).startsWith("PII");
        });
        assertThat(dataType("financial_planner_reports", "company_contact")).isEqualTo("jsonb");
        assertThat(dataType("financial_planner_reports", "selected_goals_json")).isEqualTo("jsonb");
    }

    @Test
    void personalDataIsEncryptedAtRestAndReadBackThroughJpa() {
        FinancialPlannerReport report = new FinancialPlannerReport();
        fillRequiredColumns(report);
        report.setUserId(1L);
        report.setFullName("Sample User");
        report.setEmail("sample.user@example.com");
        report.setContact("9000000001");
        report.setDob("15/03/1990");
        report.setCity("Sample City");
        report.setRequestPayload("{\"full_name\":\"Sample User\"}");
        report.setCompanyContact("{}");
        Long id = reports.save(report).getId();

        Map<String, Object> raw = jdbc.queryForMap(
                "SELECT full_name, email, dob, city, request_payload FROM financial_planner_reports WHERE id = ?", id);
        assertThat(raw.values()).allSatisfy(value -> assertThat(value.toString()).startsWith("enc:v1:k2:")
                .doesNotContain("Sample User").doesNotContain("1990").doesNotContain("Sample City"));
        assertThat(reports.findById(id)).get().satisfies(found -> {
            assertThat(found.getEmail()).isEqualTo("sample.user@example.com");
            assertThat(found.getDob()).isEqualTo("15/03/1990");
            assertThat(found.getCity()).isEqualTo("Sample City");
        });
    }

    /** Sets the NOT NULL columns the way ReportService does for a request with zero amounts and no insurance. */
    private static void fillRequiredColumns(FinancialPlannerReport report) {
        report.setStatus("report_requested");
        report.setDependents(0);
        report.setChildrenCount(0);
        report.setCalculationStatusCode(0);
        report.setGoalTypeEngine(false);
        List.<java.util.function.Consumer<Boolean>>of(report::setExistingLifeTerm, report::setExistingHealth,
                report::setExistingCritical, report::setExistingPersonal).forEach(set -> set.accept(false));
        List.<java.util.function.Consumer<BigDecimal>>of(report::setMonthlyIncome, report::setMonthlyExpenses,
                report::setMonthlySavings, report::setSpouseIncome, report::setExistingLifeTermCover,
                report::setExistingHealthCover, report::setExistingCriticalCover, report::setExistingPersonalCover,
                report::setEducation1Inflation, report::setEducation1LumpsumReturn, report::setEducation1SipReturn,
                report::setMarriage1Inflation, report::setMarriage1LumpsumReturn, report::setMarriage1SipReturn,
                report::setRetirementInflation, report::setRetirementPreReturn, report::setRetirementPostReturn,
                report::setWealthInflation, report::setWealthLumpsumReturn, report::setWealthSipReturn,
                report::setGenericGoalInflation, report::setGenericGoalLumpsumReturn,
                report::setGenericGoalSipReturn).forEach(set -> set.accept(BigDecimal.ZERO));
    }

    @Test
    void savingThroughJpaRefreshesUpdatedAtAndGoalsCascadeOnDelete() {
        FinancialPlannerReport report = new FinancialPlannerReport();
        fillRequiredColumns(report);
        report.setFullName("Sample User");
        report.setContact("9000000001");
        report.setEmail("sample.user@example.com");
        report.setDob("15/03/1990");
        report.setCity("Sample City");
        Long reportId = reports.save(report).getId();
        jdbc.update("UPDATE financial_planner_reports SET created_at = created_at - interval '1 day', "
                + "updated_at = updated_at - interval '1 day' WHERE id = ?", reportId);
        jdbc.update("INSERT INTO financial_planner_selected_goals (report_id, goal_key, amount) VALUES (?, 'iphone', 90000)",
                reportId);

        FinancialPlannerReport stored = reports.findById(reportId).orElseThrow();
        stored.setStatus("completed");
        reports.save(stored);
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT updated_at > created_at AS refreshed FROM financial_planner_reports WHERE id = ?", reportId);
        assertThat(row.get("refreshed")).isEqualTo(true);

        jdbc.update("DELETE FROM financial_planner_reports WHERE id = ?", reportId);
        Integer goals = jdbc.queryForObject(
                "SELECT count(*) FROM financial_planner_selected_goals WHERE report_id = ?", Integer.class, reportId);
        assertThat(goals).isZero();
    }

    @Test
    void goalAmountMustBePositive() {
        Long reportId = jdbc.queryForObject("""
                INSERT INTO financial_planner_reports (full_name, contact, email, dob, city)
                VALUES ('Sample User', '9000000001', 'sample.user@example.com', '15/03/1990', 'Sample City')
                RETURNING id""", Long.class);

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO financial_planner_selected_goals (report_id, goal_key, amount) VALUES (?, 'iphone', 0)",
                        reportId))
                .hasMessageContaining("chk_financial_planner_selected_goals_amount");
    }

    @Test
    void servesOpenApiDocumentAndHealthEndpoint() {
        ResponseEntity<String> docs = http.getForEntity("/tejas-financial-planner/openapi.json", String.class);
        assertThat(docs.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(docs.getBody()).contains("Tejas Financial Planner API", "/tejas-financial-planner/health");

        ResponseEntity<String> health = http.getForEntity("/health", String.class);
        assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> unauthenticated = http.getForEntity("/api/tejas-financial-planner/reports",
                String.class);
        assertThat(unauthenticated.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private List<String> columns(String table) {
        return jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = ? ORDER BY ordinal_position",
                String.class, table);
    }

    private String columnComment(String table, String column) {
        return jdbc.queryForObject("SELECT col_description(?::regclass, a.attnum) FROM pg_attribute a "
                + "WHERE a.attrelid = ?::regclass AND a.attname = ?", String.class, table, table, column);
    }

    private String dataType(String table, String column) {
        return jdbc.queryForObject(
                "SELECT data_type FROM information_schema.columns WHERE table_name = ? AND column_name = ?",
                String.class, table, column);
    }
}
