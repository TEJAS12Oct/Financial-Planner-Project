package com.tejas.financialplanner.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/**
 * Binds {@code tejas.*} properties exactly as Spring does at startup and
 * checks that every invalid combination stops the application. All values are
 * synthetic test values.
 */
class TejasPropertiesBindingTest {

    private static final String TEST_SECRET = "test-signing-secret-0123456789abcdef";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(PropertiesConfig.class);

    static List<String> validProperties() {
        return new ArrayList<>(List.of(
                "tejas.env=staging",
                "tejas.security.enabled=true",
                "tejas.security.api-key=test-api-key",
                "tejas.security.ip-whitelist-enabled=true",
                "tejas.security.ip-whitelist=10.0.0.1, 192.168.0.0/16 ,::1",
                "tejas.security.report-signing-secret=" + TEST_SECRET,
                "tejas.security.report-link-ttl=600",
                "tejas.rate-limit.enabled=true",
                "tejas.rate-limit.requests-per-minute=10",
                "tejas.rate-limit.burst=5",
                "tejas.network.trusted-proxies=10.0.0.0/8",
                "tejas.mail.host=smtp.example.test",
                "tejas.mail.port=587",
                "tejas.mail.username=test-user",
                "tejas.mail.password=test-password",
                "tejas.mail.from-email=reports@example.com",
                "tejas.mail.from-name=Tejas",
                "tejas.mail.use-tls=true",
                "tejas.mail.use-ssl=false",
                "tejas.brand.logo-path=assets/tejas-logo.png",
                "tejas.s3.region=ap-south-1",
                "tejas.s3.bucket-name=test-bucket",
                "tejas.s3.public-folder=publictpap",
                "tejas.encryption.active-key-id=k2",
                "tejas.encryption.active-key=" + com.tejas.financialplanner.TestSettings.TEST_KEY,
                "tejas.encryption.previous-keys=k1:" + com.tejas.financialplanner.TestSettings.OLD_TEST_KEY));
    }

    private ApplicationContextRunner with(String... overrides) {
        List<String> properties = validProperties();
        for (String override : overrides) {
            String key = override.substring(0, override.indexOf('=') + 1);
            properties.removeIf(p -> p.startsWith(key));
            properties.add(override);
        }
        return runner.withPropertyValues(properties.toArray(String[]::new));
    }

    @Test
    void bindsAllSettingsFromValidConfiguration() {
        with().run(context -> {
            assertThat(context).hasNotFailed();
            TejasProperties props = context.getBean(TejasProperties.class);

            assertThat(props.env()).isEqualTo("staging");
            assertThat(props.isProduction()).isFalse();
            assertThat(props.security().apiKey()).isEqualTo("test-api-key");
            assertThat(props.security().ipWhitelist()).containsExactly("10.0.0.1", "192.168.0.0/16", "::1");
            assertThat(props.security().reportLinkTtl()).isEqualTo(Duration.ofSeconds(600));
            assertThat(props.rateLimit().requestsPerMinute()).isEqualTo(10);
            assertThat(props.rateLimit().burst()).isEqualTo(5);
            assertThat(props.network().trustedProxies()).containsExactly("10.0.0.0/8");
            assertThat(props.mail().port()).isEqualTo(587);
            assertThat(props.mail().useTls()).isTrue();
            assertThat(props.brand().logoPath()).isEqualTo("assets/tejas-logo.png");
            assertThat(props.s3().bucketName()).isEqualTo("test-bucket");
            assertThat(props.s3().usesStaticCredentials()).isFalse();
            assertThat(props.mail().reportEmailEnabled()).isFalse();
            assertThat(props.encryption().activeKeyId()).isEqualTo("k2");
            assertThat(props.encryption().previousKeys()).hasSize(1);
        });
    }

    @Test
    void emptyListsBindAsEmptyNotNull() {
        with("tejas.security.ip-whitelist-enabled=false", "tejas.security.ip-whitelist=",
                "tejas.network.trusted-proxies=").run(context -> {
            assertThat(context).hasNotFailed();
            TejasProperties props = context.getBean(TejasProperties.class);
            assertThat(props.security().ipWhitelist()).isEmpty();
            assertThat(props.network().trustedProxies()).isEmpty();
        });
    }

    @Test
    void securityDisabledDoesNotRequireSecrets() {
        with("tejas.security.enabled=false", "tejas.security.api-key=",
                "tejas.security.report-signing-secret=", "tejas.security.report-link-ttl=0",
                "tejas.security.ip-whitelist=").run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void rateLimitDisabledAllowsZeroLimits() {
        with("tejas.rate-limit.enabled=false", "tejas.rate-limit.requests-per-minute=0",
                "tejas.rate-limit.burst=0").run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void staticS3CredentialsAreAcceptedWhenBothSet() {
        with("tejas.s3.access-key=test-access", "tejas.s3.secret-key=test-secret").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(TejasProperties.class).s3().usesStaticCredentials()).isTrue();
        });
    }

    @Test
    void sslOnlyMailIsAccepted() {
        with("tejas.mail.use-tls=false", "tejas.mail.use-ssl=true", "tejas.mail.port=465")
                .run(context -> assertThat(context).hasNotFailed());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', textBlock = """
            missing api key              | tejas.security.api-key=                          | API_KEY is required
            blank api key                | tejas.security.api-key=\s\s                      | API_KEY is required
            missing signing secret       | tejas.security.report-signing-secret=            | REPORT_SIGNING_SECRET is required
            short signing secret         | tejas.security.report-signing-secret=too-short   | at least 32 characters
            zero link ttl                | tejas.security.report-link-ttl=0                 | REPORT_LINK_TTL_SECONDS must be greater than 0
            negative link ttl            | tejas.security.report-link-ttl=-5                | REPORT_LINK_TTL_SECONDS must be greater than 0
            empty whitelist when on      | tejas.security.ip-whitelist=                     | IP_WHITELIST must contain at least one
            malformed whitelist entry    | tejas.security.ip-whitelist=10.0.0.300           | IP_WHITELIST entries must be
            hostname in whitelist        | tejas.security.ip-whitelist=office.example.com   | IP_WHITELIST entries must be
            malformed trusted proxy      | tejas.network.trusted-proxies=10.0.0.0/40        | TRUSTED_PROXIES entries must be
            zero rate per minute         | tejas.rate-limit.requests-per-minute=0           | REPORT_RATE_LIMIT_PER_MINUTE
            zero burst                   | tejas.rate-limit.burst=0                         | REPORT_RATE_LIMIT_PER_MINUTE
            missing mail host            | tejas.mail.host=                                 | mail.host
            mail port too high           | tejas.mail.port=70000                            | mail.port
            missing encryption key id    | tejas.encryption.active-key-id=                  | PII_ENCRYPTION_KEY_ID must be
            missing encryption key       | tejas.encryption.active-key=                     | PII_ENCRYPTION_KEY must be
            short encryption key         | tejas.encryption.active-key=c2hvcnQ=             | PII_ENCRYPTION_KEY must be
            bad previous key             | tejas.encryption.previous-keys=k1:c2hvcnQ=       | PII_ENCRYPTION_PREVIOUS_KEYS
            mail port zero               | tejas.mail.port=0                                | mail.port
            invalid from email           | tejas.mail.from-email=not-an-email               | mail.fromEmail
            missing from name            | tejas.mail.from-name=                            | mail.fromName
            missing logo path            | tejas.brand.logo-path=                           | brand.logoPath
            missing s3 region            | tejas.s3.region=                                 | s3.region
            missing s3 bucket            | tejas.s3.bucket-name=                            | s3.bucketName
            only s3 access key           | tejas.s3.access-key=test-access                  | must be set together
            missing env                  | tejas.env=                                       | env
            """)
    void invalidConfigurationStopsStartup(String scenario, String override, String expectedMessage) {
        with(override.strip()).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause().hasMessageContaining(expectedMessage);
        });
    }

    @Test
    void plainSmtpIsRefused() {
        with("tejas.mail.use-tls=false", "tejas.mail.use-ssl=false").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .hasMessageContaining("plain SMTP is not allowed");
        });
    }

    @Test
    void nonNumericPortStopsStartup() {
        with("tejas.mail.port=abc").run(context -> assertThat(context).hasFailed());
    }

    @Test
    void validationFailureDoesNotExposeSecrets() {
        with("tejas.security.report-signing-secret=short-secret-value").run(context -> {
            assertThat(context).hasFailed();
            assertThat(stackText(context.getStartupFailure())).doesNotContain("test-api-key");
        });
    }

    private static String stackText(Throwable failure) {
        StringBuilder text = new StringBuilder();
        for (Throwable t = failure; t != null; t = t.getCause()) {
            text.append(t.getMessage()).append('\n');
        }
        return text.toString();
    }
}
