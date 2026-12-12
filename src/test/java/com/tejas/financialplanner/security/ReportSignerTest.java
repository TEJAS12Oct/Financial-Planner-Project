package com.tejas.financialplanner.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.web.util.UriComponentsBuilder;

class ReportSignerTest {

    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final String PATH = "/api/tejas-financial-planner/reports/folder/a.pdf";

    private final ReportSigner signer = signer(true, NOW);

    @Test
    void signedLinkValidatesUntilItExpires() {
        String link = signer.sign(PATH);
        var params = UriComponentsBuilder.fromUriString(link).build().getQueryParams();

        assertThat(link).startsWith(PATH + "?expires=" + NOW.plusSeconds(900).getEpochSecond() + "&signature=");
        assertThat(signer.validate(PATH, params.getFirst("expires"), params.getFirst("signature"))).isNull();
        assertThat(signer(true, NOW.plusSeconds(900)).validate(PATH, params.getFirst("expires"),
                params.getFirst("signature"))).isNull();
        assertThat(signer(true, NOW.plusSeconds(901)).validate(PATH, params.getFirst("expires"),
                params.getFirst("signature"))).isEqualTo(ReportSigner.Failure.EXPIRED);
    }

    @Test
    void signatureMatchesTheDocumentedFormat() throws Exception {
        long expires = NOW.plusSeconds(60).getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(TestSettings.SIGNING_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String goSignature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(mac.doFinal((PATH + "\n" + expires).getBytes(StandardCharsets.UTF_8)));

        assertThat(signer.validate(PATH, Long.toString(expires), goSignature)).isNull();
    }

    @Test
    void signatureIsBoundToThePath() {
        var params = UriComponentsBuilder.fromUriString(signer.sign(PATH)).build().getQueryParams();

        assertThat(signer.validate("/api/tejas-financial-planner/reports/folder/b.pdf", params.getFirst("expires"),
                params.getFirst("signature"))).isEqualTo(ReportSigner.Failure.INVALID_SIGNATURE);
        assertThat(signer.validate(PATH, params.getFirst("expires"), "forged"))
                .isEqualTo(ReportSigner.Failure.INVALID_SIGNATURE);
    }

    @Test
    void missingOrMalformedParametersAreRejected() {
        assertThat(signer.validate(PATH, null, "sig")).isEqualTo(ReportSigner.Failure.REQUIRED);
        assertThat(signer.validate(PATH, "123", " ")).isEqualTo(ReportSigner.Failure.REQUIRED);
        assertThat(signer.validate(PATH, "soon", "sig")).isEqualTo(ReportSigner.Failure.INVALID_EXPIRY);
        assertThat(ReportSigner.Failure.EXPIRED.code()).isEqualTo("REPORT_LINK_EXPIRED_401");
        assertThat(ReportSigner.Failure.REQUIRED.message()).isEqualTo("signed report URL is required");
    }

    @Test
    void canonicalPathAddsLeadingSlashAndDropsTheQuery() {
        assertThat(ReportSigner.canonicalPath("api/x.pdf")).isEqualTo("/api/x.pdf");
        assertThat(ReportSigner.canonicalPath("/api/x.pdf?expires=1")).isEqualTo("/api/x.pdf");
        assertThat(ReportSigner.canonicalPath("not a uri %")).isEqualTo("/not a uri %");
    }

    @Test
    void disabledSignerLeavesLinksAloneAndAcceptsEverything() {
        ReportSigner off = signer(false, NOW);

        assertThat(off.enabled()).isFalse();
        assertThat(off.sign(PATH)).isEqualTo(PATH);
        assertThat(off.validate(PATH, null, null)).isNull();
        assertThat(signer.sign("")).isEmpty();
        assertThat(signer.sign(null)).isNull();
    }

    private static ReportSigner signer(boolean enabled, Instant now) {
        TejasProperties.Security security = new TejasProperties.Security(enabled, TestSettings.API_KEY, false,
                List.of(), TestSettings.SIGNING_SECRET, Duration.ofSeconds(900));
        TejasProperties props = TestSettings.properties(security, new TejasProperties.RateLimit(false, 0, 0),
                List.of(), TestSettings.mail(false), "");
        return new ReportSigner(props, Clock.fixed(now, ZoneOffset.UTC));
    }
}
