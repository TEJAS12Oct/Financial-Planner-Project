package com.tejas.financialplanner.controller;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import com.tejas.financialplanner.security.ClientIpResolver;
import com.tejas.financialplanner.security.ReportSigner;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/** Beans the security filters need in {@code @WebMvcTest} slices; synthetic settings only. */
@TestConfiguration(proxyBeanMethods = false)
@Import({ClientIpResolver.class, ReportSigner.class})
public class WebTestConfig {

    public static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");

    @Bean
    TejasProperties tejasProperties() {
        // Generous rate limit: the shared test context must not throttle the suite itself.
        return TestSettings.properties(TestSettings.security(true, List.of()),
                new TejasProperties.RateLimit(true, 60_000, 10_000), List.of(), TestSettings.mail(false), "reports");
    }

    @Bean
    Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }
}
