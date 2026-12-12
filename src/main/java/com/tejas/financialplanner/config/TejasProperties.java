package com.tejas.financialplanner.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.net.InetAddress;
import java.time.Duration;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;
import org.springframework.validation.annotation.Validated;

/**
 * Typed application settings, bound from the {@code tejas.*} keys in
 * application.yml, which reads them from environment variables. Settings are validated at startup, so a bad configuration stops the
 * application instead of failing on the first request.
 *
 * <p>Classes holding secrets override {@code toString()} so that a secret is
 * never written to a log by accident.
 */
@Validated
@ConfigurationProperties(prefix = "tejas")
public record TejasProperties(
        @NotBlank String env,
        @NotNull @Valid Security security,
        @NotNull @Valid RateLimit rateLimit,
        @NotNull @Valid Network network,
        @NotNull @Valid Mail mail,
        @NotNull @Valid Brand brand,
        @NotNull @Valid S3 s3,
        @NotNull @Valid Encryption encryption) {

    /** Shortest HMAC secret accepted for signing report links (256 bits as text). */
    static final int MIN_SIGNING_SECRET_LENGTH = 32;

    public boolean isProduction() {
        return "production".equalsIgnoreCase(env);
    }

    public record Security(
            boolean enabled,
            String apiKey,
            boolean ipWhitelistEnabled,
            List<String> ipWhitelist,
            String reportSigningSecret,
            @DurationUnit(java.time.temporal.ChronoUnit.SECONDS) Duration reportLinkTtl) {

        public Security {
            ipWhitelist = ipWhitelist == null ? List.of() : List.copyOf(ipWhitelist);
        }

        @AssertTrue(message = "API_KEY is required when SECURITY_ENABLED=true")
        public boolean isApiKeyPresentWhenEnabled() {
            return !enabled || hasText(apiKey);
        }

        @AssertTrue(message = "REPORT_SIGNING_SECRET is required when SECURITY_ENABLED=true and must be at least "
                + MIN_SIGNING_SECRET_LENGTH + " characters")
        public boolean isSigningSecretStrongWhenEnabled() {
            return !enabled || (hasText(reportSigningSecret)
                    && reportSigningSecret.trim().length() >= MIN_SIGNING_SECRET_LENGTH);
        }

        @AssertTrue(message = "REPORT_LINK_TTL_SECONDS must be greater than 0")
        public boolean isReportLinkTtlPositiveWhenEnabled() {
            return !enabled || (reportLinkTtl != null && !reportLinkTtl.isNegative() && !reportLinkTtl.isZero());
        }

        @AssertTrue(message = "IP_WHITELIST must contain at least one IP or CIDR when IP_WHITELIST_ENABLED=true")
        public boolean isIpWhitelistPresentWhenEnabled() {
            return !(enabled && ipWhitelistEnabled) || !ipWhitelist.isEmpty();
        }

        @AssertTrue(message = "IP_WHITELIST entries must be IPv4/IPv6 addresses or CIDR ranges")
        public boolean isIpWhitelistWellFormed() {
            return ipWhitelist.stream().allMatch(NetworkAddresses::isIpOrCidr);
        }

        @Override
        public String toString() {
            return "Security[enabled=" + enabled + ", apiKey=" + redact(apiKey)
                    + ", ipWhitelistEnabled=" + ipWhitelistEnabled + ", ipWhitelist=" + ipWhitelist
                    + ", reportSigningSecret=" + redact(reportSigningSecret)
                    + ", reportLinkTtl=" + reportLinkTtl + "]";
        }
    }

    public record RateLimit(boolean enabled, int requestsPerMinute, int burst) {

        @AssertTrue(message = "REPORT_RATE_LIMIT_PER_MINUTE and REPORT_RATE_LIMIT_BURST must be greater than 0 "
                + "when RATE_LIMIT_ENABLED=true")
        public boolean isLimitPositiveWhenEnabled() {
            return !enabled || (requestsPerMinute > 0 && burst > 0);
        }
    }

    /**
     * Reverse proxies whose X-Forwarded-For header is trusted when working out
     * the client IP. Empty means proxy headers are ignored.
     */
    public record Network(List<String> trustedProxies) {

        public Network {
            trustedProxies = trustedProxies == null ? List.of() : List.copyOf(trustedProxies);
        }

        @AssertTrue(message = "TRUSTED_PROXIES entries must be IPv4/IPv6 addresses or CIDR ranges")
        public boolean isTrustedProxiesWellFormed() {
            return trustedProxies.stream().allMatch(NetworkAddresses::isIpOrCidr);
        }
    }

    public record Mail(
            @NotBlank String host,
            @Min(1) @Max(65535) int port,
            String username,
            String password,
            @NotBlank @Email String fromEmail,
            @NotBlank String fromName,
            boolean useTls,
            boolean useSsl,
            boolean reportEmailEnabled) {

        /**
         * Plain SMTP would send the password unencrypted, so that configuration
         * is refused.
         */
        @AssertTrue(message = "TEJAS_SMTP_USE_TLS or TEJAS_SMTP_USE_SSL must be true; plain SMTP is not allowed")
        public boolean isEncrypted() {
            return useTls || useSsl;
        }

        @Override
        public String toString() {
            return "Mail[host=" + host + ", port=" + port + ", username=" + redact(username)
                    + ", password=" + redact(password) + ", fromEmail=" + fromEmail
                    + ", fromName=" + fromName + ", useTls=" + useTls + ", useSsl=" + useSsl
                    + ", reportEmailEnabled=" + reportEmailEnabled + "]";
        }
    }

    public record Brand(@NotBlank String logoPath) {
    }

    /**
     * S3 storage for generated PDFs. Leave both keys empty to use the AWS
     * default credential chain (for example an IAM role), which is preferred
     * over static keys.
     */
    public record S3(
            String endpoint,
            @NotBlank String region,
            String accessKey,
            String secretKey,
            @NotBlank String bucketName,
            String publicFolder) {

        @AssertTrue(message = "S3_ACCESS_KEY and S3_SECRET_KEY must be set together or both left empty")
        public boolean isStaticCredentialsComplete() {
            return hasText(accessKey) == hasText(secretKey);
        }

        public boolean usesStaticCredentials() {
            return hasText(accessKey);
        }

        @Override
        public String toString() {
            return "S3[endpoint=" + endpoint + ", region=" + region + ", accessKey=" + redact(accessKey)
                    + ", secretKey=" + redact(secretKey) + ", bucketName=" + bucketName
                    + ", publicFolder=" + publicFolder + "]";
        }
    }

    /**
     * AES-256 keys for personal data stored in the database. Keys come from
     * the secrets manager through environment variables and are never stored
     * with the data. Rows record the id of the key that encrypted them, so old
     * keys listed in {@code previousKeys} ("id:base64,id:base64") can still be
     * read after a rotation.
     */
    public record Encryption(String activeKeyId, String activeKey, List<String> previousKeys) {

        static final Pattern KEY_ID = Pattern.compile("^[A-Za-z0-9_-]{1,32}$");
        static final int KEY_BYTES = 32;

        public Encryption {
            previousKeys = previousKeys == null ? List.of() : List.copyOf(previousKeys);
        }

        @AssertTrue(message = "PII_ENCRYPTION_KEY_ID must be 1-32 letters, digits, '_' or '-'")
        public boolean isActiveKeyIdValid() {
            return activeKeyId != null && KEY_ID.matcher(activeKeyId).matches();
        }

        @AssertTrue(message = "PII_ENCRYPTION_KEY must be a base64-encoded 256-bit key")
        public boolean isActiveKeyValid() {
            return isAes256Key(activeKey);
        }

        @AssertTrue(message = "PII_ENCRYPTION_PREVIOUS_KEYS entries must be id:base64-256-bit-key")
        public boolean isPreviousKeysValid() {
            return previousKeys.stream().allMatch(entry -> {
                int colon = entry.indexOf(':');
                return colon > 0 && KEY_ID.matcher(entry.substring(0, colon)).matches()
                        && isAes256Key(entry.substring(colon + 1));
            });
        }

        static boolean isAes256Key(String base64) {
            if (!hasText(base64)) {
                return false;
            }
            try {
                return java.util.Base64.getDecoder().decode(base64.trim()).length == KEY_BYTES;
            } catch (IllegalArgumentException e) {
                return false;
            }
        }

        @Override
        public String toString() {
            return "Encryption[activeKeyId=" + activeKeyId + ", activeKey=" + redact(activeKey)
                    + ", previousKeys=" + previousKeys.size() + "]";
        }
    }

    static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    static String redact(String value) {
        return hasText(value) ? "****" : "<empty>";
    }

    /** IP and CIDR syntax checks without DNS lookups. */
    static final class NetworkAddresses {

        private static final Pattern IPV4 = Pattern.compile(
                "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
        private static final Pattern IPV6 = Pattern.compile("^[0-9a-fA-F:.]*:[0-9a-fA-F:.]*$");

        private NetworkAddresses() {
        }

        static boolean isIpOrCidr(String entry) {
            if (!hasText(entry)) {
                return false;
            }
            String value = entry.trim();
            int slash = value.indexOf('/');
            if (slash < 0) {
                return isIp(value);
            }
            String address = value.substring(0, slash);
            String prefix = value.substring(slash + 1);
            if (!isIp(address) || !prefix.matches("\\d{1,3}")) {
                return false;
            }
            int bits = Integer.parseInt(prefix);
            return bits <= (IPV4.matcher(address).matches() ? 32 : 128);
        }

        private static boolean isIp(String value) {
            if (IPV4.matcher(value).matches()) {
                return true;
            }
            if (!IPV6.matcher(value).matches()) {
                return false;
            }
            try {
                // Literal IPv6 text is parsed without a DNS lookup.
                return InetAddress.getByName(value) != null;
            } catch (java.net.UnknownHostException e) {
                return false;
            }
        }
    }
}
