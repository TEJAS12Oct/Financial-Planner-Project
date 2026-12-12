package com.tejas.financialplanner.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    static final String TITLE = "Tejas Financial Planner API";
    static final String VERSION = "1.1.0";

    @Bean
    public OpenAPI financialPlannerOpenApi() {
        return new OpenAPI().info(new Info()
                .title(TITLE)
                .version(VERSION)
                .description("Tejas APIs for generating normalized, versioned financial-planning JSON "
                        + "and retrieving stored report metadata."));
    }
}
