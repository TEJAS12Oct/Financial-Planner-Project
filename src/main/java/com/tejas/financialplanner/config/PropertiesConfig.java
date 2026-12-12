package com.tejas.financialplanner.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Registers the typed {@link TejasProperties} settings. */
@Configuration
@EnableConfigurationProperties(TejasProperties.class)
public class PropertiesConfig {
}
