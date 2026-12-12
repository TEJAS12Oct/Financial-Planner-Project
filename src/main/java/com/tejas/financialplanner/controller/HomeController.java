package com.tejas.financialplanner.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Plain HTML landing page. */
@RestController
@Tag(name = "Pages", description = "Application pages and health endpoints.")
public class HomeController {

    static final String HOME_PAGE = """
            <!doctype html>
            <html>
            <head>
            \t<meta charset="utf-8">
            \t<meta name="viewport" content="width=device-width,initial-scale=1">
            \t<title>Tejas Financial Planner API</title>
            \t<style>
            \t\tbody { font-family: "HK Grotesk", Arial, sans-serif; max-width: 900px; margin: 48px auto; padding: 0 20px; color: #172033; }
            \t\tcode { background: #f3f5f7; padding: 3px 6px; border-radius: 4px; }
            \t\ta { color: #0759c7; }
            \t</style>
            </head>
            <body>
            \t<h1>Dynamic Individual Financial Planner – Tejas </h1>
            \t<p>The API service is running.</p>
            \t<p>Swagger documentation: <a href="/tejas-financial-planner/apidocs/index.html">/apidocs/</a></p>
            \t<p>Health check: <a href="/tejas-financial-planner/health">/health</a></p>
            </body>
            </html>""";

    @Operation(operationId = "get_financial_planner_home",
            summary = "Render the Financial Planner home page")
    @GetMapping(value = {"/tejas-financial-planner", "/tejas-financial-planner/", "/"},
            produces = MediaType.TEXT_HTML_VALUE + ";charset=UTF-8")
    public String home() {
        return HOME_PAGE;
    }
}
