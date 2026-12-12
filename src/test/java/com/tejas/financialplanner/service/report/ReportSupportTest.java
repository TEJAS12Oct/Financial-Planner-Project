package com.tejas.financialplanner.service.report;

import com.tejas.financialplanner.config.AsyncConfig;
import com.tejas.financialplanner.mapper.ReportRecords;
import com.tejas.financialplanner.mapper.SelectedGoalRows;
import com.tejas.financialplanner.mapper.StructuredReportMapper;
import com.tejas.financialplanner.util.ErrorClassifier;
import com.tejas.financialplanner.util.ReportFiles;
import com.tejas.financialplanner.util.ReportPaths;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.tejas.financialplanner.service.planning.TestRequests;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.service.planning.RequestNormalizer;
import com.tejas.financialplanner.service.planning.RequestParser;
import com.tejas.financialplanner.dto.request.SelectedGoal;
import com.tejas.financialplanner.validation.RequestValidator;
import com.tejas.financialplanner.entity.FinancialPlannerSelectedGoal;
import com.tejas.financialplanner.exception.StorageException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Paths, names, records, classification and goal matching. Synthetic data only. */
class ReportSupportTest {

    // ---- ReportPaths ----

    @ParameterizedTest
    @CsvSource({"reports/a.pdf,reports,reports/a.pdf", "/reports/a.pdf,reports,reports/a.pdf",
        "a.PDF,'',a.PDF", "x/y/a.pdf,'',x/y/a.pdf"})
    void acceptsKeysInsideTheFolder(String reference, String folder, String expected) {
        assertThat(ReportPaths.validStorageKey(reference, folder)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "reports/a.txt", "reports/../secret.pdf", "reports/./a.pdf", "reports//a.pdf",
        "reports\\a.pdf/b.pdf", "other/a.pdf", "reportsx/a.pdf"})
    void rejectsUnsafeOrForeignKeys(String reference) {
        assertThatThrownBy(() -> ReportPaths.validStorageKey(reference, "reports"))
                .isInstanceOf(StorageException.class);
        assertThatThrownBy(() -> ReportPaths.validStorageKey(null, "")).isInstanceOf(StorageException.class);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
        "NULL,''",
        "' ',''",
        "publictpap/a.pdf,/api/tejas-financial-planner/reports/publictpap/a.pdf",
        "https://bucket.s3.ap-south-1.amazonaws.com/reports/a.pdf,/api/tejas-financial-planner/reports/reports/a.pdf",
        "/api/tejas-financial-planner/reports/x/a.pdf?expires=1,/api/tejas-financial-planner/reports/x/a.pdf",
        "a b.pdf,/api/tejas-financial-planner/reports/a%20b.pdf",
        "folder/../a.pdf,/api/tejas-financial-planner/reports/folder/a.pdf",
        "folder/a.txt,''",
        "/,''"})
    void buildsDownloadPaths(String stored, String expected) {
        assertThat(ReportPaths.downloadPath(stored)).isEqualTo(expected);
    }

    // ---- ReportFiles ----

    @Test
    void storageNamesHaveNoPersonalDataAndAreUnique() {
        String first = ReportFiles.storageName(TestRequests.CLOCK, 12);
        assertThat(first).matches("20261212_120000_report-12_[0-9a-f]{12}_Financial_Planning_Report\\.pdf");
        assertThat(ReportFiles.storageName(TestRequests.CLOCK, 12)).isNotEqualTo(first);
    }

    // ---- ReportRecords ----

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"true,true", "YES,true", " y ,true", "1,true", "no,false",
        "0,false", "NULL,false"})
    void flagsParse(String value, boolean expected) {
        assertThat(ReportRecords.flag(value)).isEqualTo(expected);
    }

    @Test
    void numericFlagsPrintAsText() {
        assertThat(ReportRecords.flag(1.0)).isTrue();
        assertThat(ReportRecords.flag(Boolean.TRUE)).isTrue();
        assertThat(ReportRecords.flag(2.5)).isFalse();
    }

    @Test
    void goalJsonLeavesOutEmptyOptionalFields() {
        SelectedGoal bare = new SelectedGoal("car", "Car", "instant", "", "", 1000, 0, 0, "", false, false);
        SelectedGoal full = new SelectedGoal("custom", "Custom", "long", "Long Term", "5y", 2000, 5, 3, "Boat",
                true, true);

        assertThat(ReportRecords.goalJson(bare)).containsOnlyKeys("key", "label", "type", "amount");
        assertThat(ReportRecords.goalJson(full)).containsKeys("categoryTitle", "timeline", "years", "months",
                "customName", "retirement", "annualBudget");
    }

    // ---- ErrorClassifier ----

    @ParameterizedTest
    @CsvSource({
        "monthly_income must be positive,400,VAL_001,input_validation",
        "invalid goal amount,400,VAL_001,goal_validation",
        "pdf generation: broken,500,FP_REPORT_001,pdf_generation",
        "upload PDF to S3 failed,500,FP_REPORT_001,pdf_generation",
        "s3 bucket missing,500,FP_STORAGE_001,s3_storage",
        "send SMTP message: rejected,500,FP_EMAIL_001,email_delivery",
        "serialize response: x,500,FP_RESPONSE_ERROR,response_serialization",
        "database store: x,500,FP_STORAGE_ERROR,database",
        "feasibility failed,500,FP_CALC_001,feasibility_engine",
        "score failed,500,FP_CALC_001,score_engine",
        "insurance failed,500,FP_CALC_001,insurance_engine",
        "allocation failed,500,FP_CALC_001,investment_allocation_engine",
        "recommendation failed,500,FP_CALC_001,recommendation_engine",
        "cashflow failed,500,FP_CALC_001,profile_cashflow_engine",
        "something else,500,FP_CALC_001,tejas_planning_engine"})
    void classifiesErrors(String message, int status, String code, String module) {
        ErrorClassifier.Detail detail = ErrorClassifier.classify(message);
        assertThat(detail.httpStatus()).isEqualTo(status);
        assertThat(detail.code()).isEqualTo(code);
        assertThat(detail.module()).isEqualTo(module);
        assertThat(ErrorClassifier.classify(" ").message()).isEqualTo("Financial planner operation failed");
    }

    // ---- SelectedGoalRows ----

    @ParameterizedTest
    @CsvSource({"Child Education Planning,child_education", "  home-purchase  ,home_purchase",
        "Retirement Financial Report Chart,retirement", "'',''"})
    void normalizesGoalKeys(String value, String expected) {
        assertThat(SelectedGoalRows.normalizeKey(value)).isEqualTo(expected);
    }

    @Test
    void goalRowsMatchEngineReportsAndFallBackToRequestValues() {
        FinancialPlannerRequest request = ReportFixtures.marriedRequest();
        PlanningResponse planning = ReportFixtures.planning(request);
        SelectedGoal extra = new SelectedGoal("extra_goal", "", "short", "", "", 2500, 1, 0, "", false, false);
        List<SelectedGoal> goals = new java.util.ArrayList<>(request.selectedGoals());
        goals.add(extra);

        List<FinancialPlannerSelectedGoal> rows = SelectedGoalRows.build(9, goals, planning.data().reports(),
                ReportFixtures.MAPPER);

        assertThat(rows).hasSize(goals.size());
        assertThat(rows.get(0).getReportId()).isEqualTo(9L);
        assertThat(rows.get(0).getGoalSequence()).isEqualTo(1);
        assertThat(rows.get(0).getGoalName()).isNotBlank();
        FinancialPlannerSelectedGoal fallback = rows.get(rows.size() - 1);
        if (planning.data().reports().size() < goals.size()) {
            assertThat(fallback.getGoalLabel()).isEqualTo("extra_goal");
            assertThat(fallback.getType()).isEqualTo("extra_goal");
            assertThat(fallback.getTargetAmount()).isNotBlank();
            assertThat(fallback.getSummary()).isEqualTo("{}");
        }
    }

    // ---- StructuredReportMapper ----

    @Test
    void structuredResponseUsesFixedNamesAndOrder() throws Exception {
        PlanningResponse planning = ReportFixtures.planning(ReportFixtures.marriedRequest());
        String json = new String(ReportFixtures.structuredJson(planning), StandardCharsets.UTF_8);

        assertThat(json).startsWith("{\"api_version\":");
        assertThat(json).contains("\"response_type\":\"structured_json\"", "\"success\":true",
                StructuredReportMapper.MESSAGE);
    }

    // ---- ReportRequests ----

    @Test
    void requestsAreParsedNormalizedAndValidated() {
        ReportRequests requests = new ReportRequests(new RequestParser(TestRequests.MAPPER, TestRequests.CLOCK),
                new RequestNormalizer(), new RequestValidator(TestRequests.CLOCK));

        assertThat(requests.read(ReportFixtures.marriedBody()).selectedGoals()).isNotEmpty();
        assertThatThrownBy(() -> requests.read(null)).hasMessage("Invalid financial planner request payload");
        assertThatThrownBy(() -> requests.read("{".getBytes())).isInstanceOf(
                ReportRequests.InvalidRequestException.class);
        var invalid = TestRequests.validMarried();
        invalid.put("monthly_income", "-5");
        assertThatThrownBy(() -> requests.read(invalid.toString().getBytes()))
                .isInstanceOf(ReportRequests.InvalidRequestException.class);
    }

    // ---- ReportPdfJob ----

    @Test
    void backgroundJobLogsFailuresInsteadOfThrowing() {
        ReportService service = mock(ReportService.class);
        doThrow(new IllegalStateException("boom")).when(service).processPdf(3);

        new ReportPdfJob(service).run(3);
        new ReportPdfJob(service).run(4);

        verify(service).processPdf(4);
        assertThat(new AsyncConfig().reportExecutor()).isNotNull();
    }
}
