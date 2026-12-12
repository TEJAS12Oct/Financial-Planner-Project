package com.tejas.financialplanner.security;

import com.tejas.financialplanner.config.TejasProperties;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * Signs and checks expiring report download links.
 * Signature: base64url(HMAC-SHA256(secret, path + "\n" + expiresEpochSeconds)).
 */
@Component
public class ReportSigner {

    /** Why a link was rejected; the code is returned to the client. */
    public enum Failure {
        REQUIRED("REPORT_LINK_REQUIRED_401", "signed report URL is required"),
        INVALID_EXPIRY("REPORT_LINK_INVALID_401", "invalid report URL expiry"),
        EXPIRED("REPORT_LINK_EXPIRED_401", "report URL has expired; request a new report link"),
        INVALID_SIGNATURE("REPORT_LINK_INVALID_401", "invalid report URL signature");

        private final String code;
        private final String message;

        Failure(String code, String message) {
            this.code = code;
            this.message = message;
        }

        public String code() {
            return code;
        }

        public String message() {
            return message;
        }
    }

    private final boolean enabled;
    private final byte[] secret;
    private final Duration ttl;
    private final Clock clock;

    public ReportSigner(TejasProperties properties, Clock clock) {
        TejasProperties.Security security = properties.security();
        this.enabled = security.enabled();
        String configured = security.reportSigningSecret();
        this.secret = configured == null ? new byte[0] : configured.trim().getBytes(StandardCharsets.UTF_8);
        this.ttl = security.reportLinkTtl();
        this.clock = clock;
    }

    public boolean enabled() {
        return enabled;
    }

    /** Adds expires and signature parameters; returns the path unchanged when signing is off. */
    public String sign(String rawPath) {
        if (!enabled || rawPath == null || rawPath.isBlank()) {
            return rawPath;
        }
        String path = canonicalPath(rawPath);
        long expires = clock.instant().plus(ttl).getEpochSecond();
        return path + (path.contains("?") ? "&" : "?") + "expires=" + expires + "&signature=" + signature(path, expires);
    }

    /** Checks a request; returns null when the link is valid or signing is off. */
    public Failure validate(String rawPath, String expiresText, String signature) {
        if (!enabled) {
            return null;
        }
        if (expiresText == null || expiresText.isBlank() || signature == null || signature.isBlank()) {
            return Failure.REQUIRED;
        }
        long expires;
        try {
            expires = Long.parseLong(expiresText);
        } catch (NumberFormatException e) {
            return Failure.INVALID_EXPIRY;
        }
        if (clock.instant().getEpochSecond() > expires) {
            return Failure.EXPIRED;
        }
        byte[] expected = signature(canonicalPath(rawPath), expires).getBytes(StandardCharsets.US_ASCII);
        boolean same = MessageDigest.isEqual(expected, signature.getBytes(StandardCharsets.UTF_8));
        return same ? null : Failure.INVALID_SIGNATURE;
    }

    private String signature(String path, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            mac.update(path.getBytes(StandardCharsets.UTF_8));
            mac.update((byte) '\n');
            mac.update(Long.toString(expires).getBytes(StandardCharsets.US_ASCII));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal());
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException("report link signing is unavailable", e);
        }
    }

    static String canonicalPath(String rawPath) {
        String path = rawPath.trim();
        try {
            String parsed = new URI(path).getPath();
            if (parsed != null && !parsed.isEmpty()) {
                path = parsed;
            }
        } catch (URISyntaxException e) {
            // Use the text as given.
        }
        return path.startsWith("/") ? path : "/" + path;
    }
}
