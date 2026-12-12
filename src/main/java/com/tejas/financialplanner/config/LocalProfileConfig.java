package com.tejas.financialplanner.config;

import com.tejas.financialplanner.service.mail.LoggingMailSender;
import com.tejas.financialplanner.service.storage.LocalFileReportStorage;
import com.tejas.financialplanner.service.storage.ReportStorage;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * "local" profile for testing on a developer machine: PDFs are saved in a local
 * folder instead of S3 and no email is sent. Refuses to start when ENV is
 * production.
 */
@Configuration(proxyBeanMethods = false)
@Profile("local")
public class LocalProfileConfig {

    public LocalProfileConfig(TejasProperties properties) {
        if (properties.isProduction()) {
            throw new IllegalStateException("the local profile must not be used with ENV=production");
        }
    }

    @Bean
    ReportStorage reportStorage(@Value("${LOCAL_REPORTS_DIR:target/local-reports}") String directory) {
        return new LocalFileReportStorage(Path.of(directory));
    }

    @Bean
    JavaMailSender javaMailSender() {
        return new LoggingMailSender();
    }
}
