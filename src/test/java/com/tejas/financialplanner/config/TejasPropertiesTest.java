package com.tejas.financialplanner.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.tejas.financialplanner.config.TejasProperties.Brand;
import com.tejas.financialplanner.config.TejasProperties.Mail;
import com.tejas.financialplanner.config.TejasProperties.Network;
import com.tejas.financialplanner.config.TejasProperties.NetworkAddresses;
import com.tejas.financialplanner.config.TejasProperties.RateLimit;
import com.tejas.financialplanner.config.TejasProperties.S3;
import com.tejas.financialplanner.config.TejasProperties.Security;
import java.time.Duration;
import java.util.List;
import com.tejas.financialplanner.config.TejasProperties.Encryption;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** Direct unit tests of the property records, independent of Spring binding. */
class TejasPropertiesTest {

    private static final String SECRET = "test-signing-secret-0123456789abcdef";

    private static Security security(boolean enabled, String apiKey, String secret, Duration ttl) {
        return new Security(enabled, apiKey, false, null, secret, ttl);
    }

    @Test
    void productionIsDetectedCaseInsensitively() {
        assertThat(properties("production").isProduction()).isTrue();
        assertThat(properties("PRODUCTION").isProduction()).isTrue();
        assertThat(properties("staging").isProduction()).isFalse();
    }

    @Test
    void nullListsBecomeEmptyAndListsAreImmutable() {
        Security security = new Security(true, "k", false, null, SECRET, Duration.ofMinutes(5));
        Network network = new Network(null);

        assertThat(security.ipWhitelist()).isEmpty();
        assertThat(network.trustedProxies()).isEmpty();
        assertThat(new Network(List.of("10.0.0.1")).trustedProxies()).isUnmodifiable();
    }

    @Test
    void securityChecksPassWhenEnabledAndComplete() {
        Security security = security(true, "test-api-key", SECRET, Duration.ofSeconds(1));

        assertThat(security.isApiKeyPresentWhenEnabled()).isTrue();
        assertThat(security.isSigningSecretStrongWhenEnabled()).isTrue();
        assertThat(security.isReportLinkTtlPositiveWhenEnabled()).isTrue();
        assertThat(security.isIpWhitelistPresentWhenEnabled()).isTrue();
    }

    @Test
    void securityChecksFailWhenEnabledAndIncomplete() {
        Security security = security(true, " ", "x".repeat(31), null);

        assertThat(security.isApiKeyPresentWhenEnabled()).isFalse();
        assertThat(security.isSigningSecretStrongWhenEnabled()).isFalse();
        assertThat(security.isReportLinkTtlPositiveWhenEnabled()).isFalse();
    }

    @Test
    void signingSecretOfExactlyMinimumLengthIsAccepted() {
        Security security = security(true, "k", "x".repeat(TejasProperties.MIN_SIGNING_SECRET_LENGTH),
                Duration.ofSeconds(1));
        assertThat(security.isSigningSecretStrongWhenEnabled()).isTrue();
    }

    @Test
    void signingSecretLengthIgnoresSurroundingWhitespace() {
        Security security = security(true, "k", "  " + "x".repeat(31) + "  ", Duration.ofSeconds(1));
        assertThat(security.isSigningSecretStrongWhenEnabled()).isFalse();
    }

    @Test
    void disabledSecuritySkipsAllRequiredChecks() {
        Security security = new Security(false, null, true, List.of(), null, Duration.ZERO);

        assertThat(security.isApiKeyPresentWhenEnabled()).isTrue();
        assertThat(security.isSigningSecretStrongWhenEnabled()).isTrue();
        assertThat(security.isReportLinkTtlPositiveWhenEnabled()).isTrue();
        assertThat(security.isIpWhitelistPresentWhenEnabled()).isTrue();
    }

    @Test
    void whitelistIsRequiredOnlyWhenBothFlagsAreOn() {
        assertThat(new Security(true, "k", true, List.of(), SECRET, Duration.ofSeconds(1))
                .isIpWhitelistPresentWhenEnabled()).isFalse();
        assertThat(new Security(true, "k", false, List.of(), SECRET, Duration.ofSeconds(1))
                .isIpWhitelistPresentWhenEnabled()).isTrue();
        assertThat(new Security(true, "k", true, List.of("10.0.0.1"), SECRET, Duration.ofSeconds(1))
                .isIpWhitelistPresentWhenEnabled()).isTrue();
    }

    @Test
    void securityToStringRedactsSecrets() {
        String text = security(true, "test-api-key", SECRET, Duration.ofSeconds(60)).toString();

        assertThat(text).doesNotContain("test-api-key").doesNotContain(SECRET).contains("apiKey=****");
        assertThat(security(false, null, "", null).toString())
                .contains("apiKey=<empty>", "reportSigningSecret=<empty>");
    }

    @Test
    void mailToStringRedactsCredentials() {
        Mail mail = new Mail("smtp.example.test", 587, "test-user", "test-password",
                "reports@example.com", "Tejas", true, false, true);

        assertThat(mail.toString()).doesNotContain("test-user").doesNotContain("test-password")
                .contains("host=smtp.example.test", "username=****", "password=****", "reportEmailEnabled=true");
    }

    @Test
    void mailMustUseTlsOrSsl() {
        assertThat(mail(true, false).isEncrypted()).isTrue();
        assertThat(mail(false, true).isEncrypted()).isTrue();
        assertThat(mail(true, true).isEncrypted()).isTrue();
        assertThat(mail(false, false).isEncrypted()).isFalse();
    }

    @Test
    void s3CredentialsMustBePairedAndAreRedacted() {
        S3 none = new S3("", "ap-south-1", "", "", "bucket", "folder");
        S3 both = new S3("", "ap-south-1", "test-access", "test-secret", "bucket", "folder");
        S3 onlySecret = new S3("", "ap-south-1", null, "test-secret", "bucket", "folder");

        assertThat(none.isStaticCredentialsComplete()).isTrue();
        assertThat(none.usesStaticCredentials()).isFalse();
        assertThat(both.isStaticCredentialsComplete()).isTrue();
        assertThat(both.usesStaticCredentials()).isTrue();
        assertThat(onlySecret.isStaticCredentialsComplete()).isFalse();
        assertThat(both.toString()).doesNotContain("test-access").doesNotContain("test-secret")
                .contains("bucketName=bucket");
    }

    @Test
    void rateLimitRequiresPositiveValuesOnlyWhenEnabled() {
        assertThat(new RateLimit(true, 1, 1).isLimitPositiveWhenEnabled()).isTrue();
        assertThat(new RateLimit(true, 0, 1).isLimitPositiveWhenEnabled()).isFalse();
        assertThat(new RateLimit(true, 1, 0).isLimitPositiveWhenEnabled()).isFalse();
        assertThat(new RateLimit(true, -1, 5).isLimitPositiveWhenEnabled()).isFalse();
        assertThat(new RateLimit(false, 0, 0).isLimitPositiveWhenEnabled()).isTrue();
    }

    @Test
    void networkValidatesEveryTrustedProxy() {
        assertThat(new Network(List.of("10.0.0.0/8", "::1")).isTrustedProxiesWellFormed()).isTrue();
        assertThat(new Network(List.of("10.0.0.0/8", "bad")).isTrustedProxiesWellFormed()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"10.0.0.1", "0.0.0.0", "255.255.255.255", " 192.168.1.10 ", "10.0.0.0/8",
            "192.168.0.0/16", "10.0.0.1/32", "10.0.0.0/0", "::1", "2001:db8::1", "2001:db8::/32", "::/0",
            "fe80::1/128", "::ffff:10.0.0.1"})
    void acceptsValidIpAndCidrEntries(String entry) {
        assertThat(NetworkAddresses.isIpOrCidr(entry)).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "10.0.0.256", "10.0.0", "10.0.0.1.5", "01.2.3.4x", "10.0.0.0/33",
            "10.0.0.0/", "10.0.0.0/-1", "10.0.0.0/abc", "2001:db8::/129", "localhost", "example.com",
            "gggg::1", "1:2:3:4:5:6:7:8:9", "/8"})
    void rejectsInvalidIpAndCidrEntries(String entry) {
        assertThat(NetworkAddresses.isIpOrCidr(entry)).isFalse();
    }

    @Test
    void redactHelpersHandleNullBlankAndValues() {
        assertThat(TejasProperties.hasText(null)).isFalse();
        assertThat(TejasProperties.hasText("  ")).isFalse();
        assertThat(TejasProperties.hasText("x")).isTrue();
        assertThat(TejasProperties.redact(null)).isEqualTo("<empty>");
        assertThat(TejasProperties.redact("value")).isEqualTo("****");
    }

    private static Mail mail(boolean tls, boolean ssl) {
        return new Mail("smtp.example.test", 587, "", "", "reports@example.com", "Tejas", tls, ssl, false);
    }

    private static TejasProperties properties(String env) {
        return new TejasProperties(env,
                security(true, "k", SECRET, Duration.ofSeconds(1)),
                new RateLimit(true, 1, 1),
                new Network(List.of()),
                mail(true, false),
                new Brand("logo.png"),
                new S3("", "ap-south-1", "", "", "bucket", ""),
                com.tejas.financialplanner.TestSettings.encryption());
    }

    @Test
    void encryptionAcceptsBase64Aes256KeysAndRedactsThem() {
        Encryption valid = com.tejas.financialplanner.TestSettings.encryption();

        assertThat(valid.isActiveKeyIdValid()).isTrue();
        assertThat(valid.isActiveKeyValid()).isTrue();
        assertThat(valid.isPreviousKeysValid()).isTrue();
        assertThat(valid.toString()).doesNotContain(com.tejas.financialplanner.TestSettings.TEST_KEY)
                .contains("activeKeyId=k2", "activeKey=****", "previousKeys=1");
        assertThat(new Encryption("k", "", null).previousKeys()).isEmpty();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"has space", "id.with.dot", "123456789012345678901234567890123"})
    void encryptionRejectsBadKeyIds(String keyId) {
        assertThat(new Encryption(keyId, com.tejas.financialplanner.TestSettings.TEST_KEY, List.of())
                .isActiveKeyIdValid()).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"not base64 !", "c2hvcnQ=", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8gIQ=="})
    void encryptionRejectsKeysThatAreNot256Bits(String key) {
        assertThat(new Encryption("k1", key, List.of()).isActiveKeyValid()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"no-colon", ":" + com.tejas.financialplanner.TestSettings.TEST_KEY, "bad id:"
            + com.tejas.financialplanner.TestSettings.TEST_KEY, "k1:c2hvcnQ="})
    void encryptionRejectsMalformedPreviousKeys(String entry) {
        assertThat(new Encryption("k2", com.tejas.financialplanner.TestSettings.TEST_KEY, List.of(entry))
                .isPreviousKeysValid()).isFalse();
    }
}
