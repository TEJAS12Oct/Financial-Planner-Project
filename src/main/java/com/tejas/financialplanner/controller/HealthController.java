package com.tejas.financialplanner.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Health endpoints. Both the prefixed path and the bare path are served
 * because some ingress configurations strip the service prefix.
 */
@RestController
@Tag(name = "Pages", description = "Application pages and health endpoints.")
public class HealthController {

    static final String RUNNING_MESSAGE = "Financial Planner service is running";

    @Operation(operationId = "get_financial_planner_health",
            summary = "Check Financial Planner service health")
    @GetMapping({"/tejas-financial-planner/health", "/health"})
    public HealthResponse health() {
        return new HealthResponse(true, RUNNING_MESSAGE);
    }

    public record HealthResponse(boolean success, String message) {
    }
}
