package com.tejas.financialplanner;

import com.tejas.financialplanner.config.TejasProperties;
import java.time.Duration;
import java.util.List;

/** Synthetic application settings for unit tests. No value here is a real credential. */
public final class TestSettings {

    /** A synthetic AES-256 key: the bytes 0x00 to 0x1f. */
    public static final String TEST_KEY = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
    /** A second synthetic AES-256 key: the bytes 0x20 to 0x3f. */
    public static final String OLD_TEST_KEY = "ICEiIyQlJicoKSorLC0uLzAxMjM0NTY3ODk6Ozw9Pj8=";
    public static final String API_KEY = "test-api-key";
    public static final String SIGNING_SECRET = "test-signing-secret-0123456789abcdef";

    private TestSettings() {
    }

    public static TejasProperties.Encryption encryption() {
        return new TejasProperties.Encryption("k2", TEST_KEY, List.of("k1:" + OLD_TEST_KEY));
    }

    public static TejasProperties.Mail mail(boolean reportEmailEnabled) {
        return new TejasProperties.Mail("smtp.example.test", 587, "test-user", "test-password",
                "reports@example.com", "Tejas", true, false, reportEmailEnabled);
    }

    public static TejasProperties.Security security(boolean enabled, List<String> ipAllowList) {
        return new TejasProperties.Security(enabled, API_KEY, !ipAllowList.isEmpty(), ipAllowList,
                SIGNING_SECRET, Duration.ofSeconds(900));
    }

    public static TejasProperties properties() {
        return properties(security(true, List.of()), new TejasProperties.RateLimit(true, 60, 2),
                List.of(), mail(false), "");
    }

    public static TejasProperties properties(TejasProperties.Security security, TejasProperties.RateLimit rate,
                                              List<String> trustedProxies, TejasProperties.Mail mail,
                                              String folder) {
        return new TejasProperties("test", security, rate, new TejasProperties.Network(trustedProxies), mail,
                new TejasProperties.Brand("classpath:brand/tejas-logo.png"),
                new TejasProperties.S3("", "ap-south-1", "", "", "test-bucket", folder), encryption());
    }
}
