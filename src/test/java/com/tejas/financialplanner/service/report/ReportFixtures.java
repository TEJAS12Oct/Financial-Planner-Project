package com.tejas.financialplanner.service.report;

import com.tejas.financialplanner.mapper.StructuredReportMapper;
import com.tejas.financialplanner.service.planning.TestRequests;
import com.tejas.financialplanner.service.planning.PlanningEngine;
import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.response.PlanningResponse;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.exception.RequestParseException;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Synthetic requests and engine results shared by report, PDF and web tests. */
public final class ReportFixtures {

    public static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules();

    private ReportFixtures() {
    }

    public static FinancialPlannerRequest marriedRequest() {
        try {
            return TestRequests.parseAndNormalize(TestRequests.validMarried());
        } catch (RequestParseException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] marriedBody() {
        return TestRequests.validMarried().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    public static PlanningResponse planning(FinancialPlannerRequest request) {
        try {
            return new PlanningEngine(TestRequests.CLOCK).calculate(request);
        } catch (PlanningException e) {
            throw new IllegalStateException(e);
        }
    }

    public static byte[] structuredJson(PlanningResponse planning) {
        try {
            return MAPPER.writeValueAsBytes(StructuredReportMapper.toStructured(planning));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
