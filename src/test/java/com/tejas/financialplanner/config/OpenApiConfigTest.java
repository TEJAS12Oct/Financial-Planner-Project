package com.tejas.financialplanner.config;

import static org.assertj.core.api.Assertions.assertThat;

import io.swagger.v3.oas.models.OpenAPI;
import org.junit.jupiter.api.Test;

class OpenApiConfigTest {

    @Test
    void describesTheApiWithTitleAndVersion() {
        OpenAPI openApi = new OpenApiConfig().financialPlannerOpenApi();

        assertThat(openApi.getInfo().getTitle()).isEqualTo("Tejas Financial Planner API");
        assertThat(openApi.getInfo().getVersion()).isEqualTo("1.1.0");
        assertThat(openApi.getInfo().getDescription()).contains("financial-planning JSON");
    }
}
