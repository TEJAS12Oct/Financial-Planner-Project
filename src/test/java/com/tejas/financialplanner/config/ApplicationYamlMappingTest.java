package com.tejas.financialplanner.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Loads the real application.yml and checks that each environment
 * variable name lands in the right property. Values are synthetic;
 * they are supplied as system properties, which resolve the same placeholders
 * as environment variables.
 */
class ApplicationYamlMappingTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(PropertiesConfig.class);

    private static final String[] REQUIRED_ENV = {
            "API_KEY=test-api-key",
            "REPORT_SIGNING_SECRET=test-signing-secret-0123456789abcdef",
            "TEJAS_SMTP_HOST=smtp.example.test",
            "TEJAS_SMTP_FROM_EMAIL=reports@example.com",
            "S3_REGION=ap-south-1",
            "S3_BUCKET_NAME=test-bucket",
            "PII_ENCRYPTION_KEY_ID=k2",
            "PII_ENCRYPTION_KEY=" + com.tejas.financialplanner.TestSettings.TEST_KEY};

    @Test
    void goEnvironmentVariableNamesMapToProperties() {
        runner.withSystemProperties(REQUIRED_ENV)
                .withSystemProperties(
                        "ENV=production",
                        "IP_WHITELIST_ENABLED=true",
                        "IP_WHITELIST=10.0.0.1,10.1.0.0/16",
                        "REPORT_LINK_TTL_SECONDS=120",
                        "REPORT_RATE_LIMIT_PER_MINUTE=30",
                        "REPORT_RATE_LIMIT_BURST=7",
                        "TRUSTED_PROXIES=10.0.0.0/8",
                        "TEJAS_SMTP_PORT=465",
                        "TEJAS_SMTP_USE_TLS=false",
                        "TEJAS_SMTP_USE_SSL=true",
                        "TEJAS_SMTP_FROM_NAME=Tejas Reports",
                        "TEJAS_LOGO_PATH=assets/custom-logo.png",
                        "S3_PUBLIC_FOLDER=publictpap",
                        "REPORT_EMAIL_ENABLED=true",
                        "PII_ENCRYPTION_PREVIOUS_KEYS=k1:" + com.tejas.financialplanner.TestSettings.OLD_TEST_KEY)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    TejasProperties props = context.getBean(TejasProperties.class);

                    assertThat(props.isProduction()).isTrue();
                    assertThat(props.security().apiKey()).isEqualTo("test-api-key");
                    assertThat(props.security().ipWhitelistEnabled()).isTrue();
                    assertThat(props.security().ipWhitelist()).containsExactly("10.0.0.1", "10.1.0.0/16");
                    assertThat(props.security().reportLinkTtl()).isEqualTo(Duration.ofSeconds(120));
                    assertThat(props.rateLimit().requestsPerMinute()).isEqualTo(30);
                    assertThat(props.rateLimit().burst()).isEqualTo(7);
                    assertThat(props.network().trustedProxies()).containsExactly("10.0.0.0/8");
                    assertThat(props.mail().port()).isEqualTo(465);
                    assertThat(props.mail().useSsl()).isTrue();
                    assertThat(props.mail().fromName()).isEqualTo("Tejas Reports");
                    assertThat(props.brand().logoPath()).isEqualTo("assets/custom-logo.png");
                    assertThat(props.s3().publicFolder()).isEqualTo("publictpap");
                    assertThat(props.mail().reportEmailEnabled()).isTrue();
                    assertThat(props.encryption().activeKeyId()).isEqualTo("k2");
                    assertThat(props.encryption().activeKey())
                            .isEqualTo(com.tejas.financialplanner.TestSettings.TEST_KEY);
                    assertThat(props.encryption().previousKeys()).hasSize(1);
                });
    }

    @Test
    void safeDefaultsApplyWhenOptionalVariablesAreUnset() {
        runner.withSystemProperties(REQUIRED_ENV).run(context -> {
            assertThat(context).hasNotFailed();
            TejasProperties props = context.getBean(TejasProperties.class);

            assertThat(props.env()).isEqualTo("development");
            assertThat(props.security().enabled()).isTrue();
            assertThat(props.security().ipWhitelistEnabled()).isFalse();
            assertThat(props.security().reportLinkTtl()).isEqualTo(Duration.ofSeconds(900));
            assertThat(props.rateLimit().enabled()).isTrue();
            assertThat(props.network().trustedProxies()).isEmpty();
            assertThat(props.mail().port()).isEqualTo(587);
            assertThat(props.mail().useTls()).isTrue();
            assertThat(props.mail().useSsl()).isFalse();
            assertThat(props.s3().usesStaticCredentials()).isFalse();
            assertThat(props.mail().reportEmailEnabled()).isFalse();
            assertThat(props.brand().logoPath()).isEqualTo("classpath:brand/tejas-logo.png");
            assertThat(props.encryption().previousKeys()).isEmpty();
        });
    }

    @Test
    void startupFailsWhenSecretsAreMissingBecauseSecurityIsOnByDefault() {
        runner.withSystemProperties(
                        "TEJAS_SMTP_HOST=smtp.example.test",
                        "TEJAS_SMTP_FROM_EMAIL=reports@example.com",
                        "S3_REGION=ap-south-1",
                        "S3_BUCKET_NAME=test-bucket")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("API_KEY is required");
                });
    }

    /**
     * An unset variable must fail validation rather than bind the literal
     * "${VAR}" placeholder text as the value.
     */
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "TEJAS_SMTP_HOST, mail.host",
            "TEJAS_SMTP_FROM_EMAIL, mail.fromEmail",
            "S3_REGION, s3.region",
            "S3_BUCKET_NAME, s3.bucketName",
            "PII_ENCRYPTION_KEY_ID, PII_ENCRYPTION_KEY_ID",
            "PII_ENCRYPTION_KEY, PII_ENCRYPTION_KEY must be"})
    void startupFailsWhenARequiredVariableIsUnset(String variable, String property) {
        String[] withoutVariable = java.util.Arrays.stream(REQUIRED_ENV)
                .filter(entry -> !entry.startsWith(variable + "="))
                .toArray(String[]::new);

        runner.withSystemProperties(withoutVariable).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining(property);
        });
    }
}
