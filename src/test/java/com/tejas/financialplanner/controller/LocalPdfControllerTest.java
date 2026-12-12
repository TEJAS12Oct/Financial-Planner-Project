package com.tejas.financialplanner.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.exception.PlanningException;
import com.tejas.financialplanner.dto.request.FinancialPlannerRequest;
import com.tejas.financialplanner.service.report.ReportFixtures;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.service.report.ReportService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@ActiveProfiles("local")
@Import(WebTestConfig.class)
@WebMvcTest(LocalPdfController.class)
class LocalPdfControllerTest {

    private static final String URL = "/api/tejas-financial-planner/local/report-pdf";
    private static final FinancialPlannerRequest REQUEST = ReportFixtures.marriedRequest();

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private ReportRequests requests;
    @MockitoBean
    private ReportService service;

    @Test
    void returnsThePdfAsADownloadWithoutStoringAnything() throws Exception {
        when(requests.read(any())).thenReturn(REQUEST);
        when(service.calculate(REQUEST)).thenReturn(new ReportService.Calculation(
                ReportFixtures.planning(REQUEST), new byte[0]));
        when(service.renderPdf(any())).thenReturn(new byte[] {'%', 'P', 'D', 'F'});

        mvc.perform(post(URL).header("X-API-Key", TestSettings.API_KEY).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"Tejas_Financial_Planning_Report.pdf\""))
                .andExpect(content().bytes(new byte[] {'%', 'P', 'D', 'F'}));
        verify(service, never()).createRequest(org.mockito.ArgumentMatchers.anyLong(), any(), any(), any());
    }

    @Test
    void validationAndPlanningErrorsReturnJson() throws Exception {
        when(requests.read(any())).thenThrow(new ReportRequests.InvalidRequestException("full_name is required"));
        mvc.perform(post(URL).header("X-API-Key", TestSettings.API_KEY).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("full_name is required"));

        org.mockito.Mockito.reset(requests);
        when(requests.read(any())).thenReturn(REQUEST);
        when(service.calculate(REQUEST)).thenThrow(new PlanningException("score engine failed"));
        mvc.perform(post(URL).header("X-API-Key", TestSettings.API_KEY).contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("FP_CALC_001"));
    }
}
