package com.tejas.financialplanner.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.DelegatingServletInputStream;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

/** Each filter run directly against mock requests; settings are synthetic. */
class FiltersTest {

    private static final String API = "/api/tejas-financial-planner";
    private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    // ---- security headers ----

    @Test
    void apiResponsesGetStrictHeaders() throws Exception {
        MockHttpServletResponse response = run(new SecurityHeadersFilter(), get(API + "/reports"));

        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(response.getHeader("X-XSS-Protection")).isEqualTo("0");
        assertThat(response.getHeader("Referrer-Policy")).isEqualTo("no-referrer");
        assertThat(response.getHeader("X-Frame-Options")).isEqualTo("DENY");
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.API_CSP);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/tejas-financial-planner/apidocs/index.html", "/tejas-financial-planner/openapi.json",
        "/swagger-ui/index.html", "/v3/api-docs"})
    void docsPagesMayBeFramedBySameOrigin(String path) throws Exception {
        MockHttpServletResponse response = run(new SecurityHeadersFilter(), get(path));

        assertThat(response.getHeader("X-Frame-Options")).isEqualTo("SAMEORIGIN");
        assertThat(response.getHeader("Content-Security-Policy")).isEqualTo(SecurityHeadersFilter.DOCS_CSP);
    }

    @Test
    void contextPathIsStrippedBeforeMatching() {
        MockHttpServletRequest request = get("/ctx" + API + "/reports/a.pdf");
        request.setContextPath("/ctx");

        assertThat(ApiPaths.path(request)).isEqualTo(API + "/reports/a.pdf");
        assertThat(ApiPaths.isSignedDownload(request)).isTrue();
        assertThat(ApiPaths.isSignedDownload(get(API + "/reports/"))).isFalse();
    }

    // ---- body limit ----

    @Test
    void declaredOversizeBodiesAreRejected() throws Exception {
        MockHttpServletRequest request = post(API + "/report-json");
        request.setContent(new byte[(int) BodyLimitFilter.MAX_BYTES + 1]);
        MockFilterChain chain = new MockFilterChain();

        MockHttpServletResponse response = run(new BodyLimitFilter(), request, chain);

        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString()).contains("REQUEST_TOO_LARGE");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void undeclaredOversizeBodiesFailWhileReading() throws Exception {
        byte[] body = new byte[(int) BodyLimitFilter.MAX_BYTES + 10];
        MockHttpServletRequest request = new MockHttpServletRequest("POST", API + "/report-json") {
            @Override
            public long getContentLengthLong() {
                return -1;
            }

            @Override
            public jakarta.servlet.ServletInputStream getInputStream() {
                return new DelegatingServletInputStream(new java.io.ByteArrayInputStream(body));
            }
        };
        MockFilterChain chain = new MockFilterChain();
        run(new BodyLimitFilter(), request, chain);
        HttpServletRequest wrapped = (HttpServletRequest) chain.getRequest();

        assertThat(wrapped.getInputStream()).isSameAs(wrapped.getInputStream());
        assertThatThrownBy(() -> wrapped.getInputStream().readAllBytes())
                .isInstanceOf(BodyLimitFilter.RequestTooLargeException.class);
    }

    @Test
    void smallBodiesPassAndSingleByteReadsAreCounted() throws Exception {
        MockHttpServletRequest request = post(API + "/report-json");
        request.setContent("{}".getBytes());
        MockFilterChain chain = new MockFilterChain();
        run(new BodyLimitFilter(), request, chain);
        var stream = ((HttpServletRequest) chain.getRequest()).getInputStream();

        assertThat(stream.read()).isEqualTo('{');
        assertThat(stream.read()).isEqualTo('}');
        assertThat(stream.read()).isEqualTo(-1);
        assertThat(stream.isFinished()).isTrue();
        assertThat(stream.isReady()).isTrue();
    }

    @Test
    void getRequestsAreNotLimited() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        run(new BodyLimitFilter(), get(API + "/reports"), chain);
        assertThat(chain.getRequest()).isNotInstanceOf(BodyLimitFilter.LimitedRequest.class);
    }

    // ---- API key ----

    @Test
    void apiRoutesNeedTheApiKey() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter(TestSettings.properties());

        MockHttpServletResponse missing = run(filter, post(API + "/report-json"));
        assertThat(missing.getStatus()).isEqualTo(401);
        assertThat(missing.getContentAsString())
                .isEqualTo("{\"success\":false,\"code\":\"AUTH_401\",\"message\":\"invalid or missing API key\"}");

        MockHttpServletRequest wrong = post(API + "/report-json");
        wrong.addHeader("X-API-Key", "wrong-key");
        assertThat(run(filter, wrong).getStatus()).isEqualTo(401);

        MockHttpServletRequest right = post(API + "/report-json");
        right.addHeader("X-API-Key", " " + TestSettings.API_KEY + " ");
        MockFilterChain chain = new MockFilterChain();
        assertThat(run(filter, right, chain).getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    void apiKeyIsNotRequiredForDownloadsPagesOrWhenSecurityIsOff() throws Exception {
        ApiKeyFilter filter = new ApiKeyFilter(TestSettings.properties());
        assertThat(passes(filter, get(API + "/reports/folder/a.pdf"))).isTrue();
        assertThat(passes(filter, get("/tejas-financial-planner/health"))).isTrue();
        assertThat(passes(filter, get(API + "/reports"))).isFalse();
        assertThat(passes(filter, get(API))).isFalse();

        ApiKeyFilter off = new ApiKeyFilter(withSecurity(new TejasProperties.Security(false, null, false,
                List.of(), null, null)));
        assertThat(passes(off, post(API + "/report"))).isTrue();
    }

    // ---- IP allow-list ----

    @Test
    void smtpEndpointsAreLimitedToAllowedIps() throws Exception {
        TejasProperties props = withSecurity(TestSettings.security(true, List.of("10.0.0.0/8")));
        IpAllowListFilter filter = new IpAllowListFilter(props, new ClientIpResolver(props));

        MockHttpServletRequest outside = get(API + "/smtp-status");
        outside.setRemoteAddr("203.0.113.9");
        MockHttpServletResponse rejected = run(filter, outside);
        assertThat(rejected.getStatus()).isEqualTo(403);
        assertThat(rejected.getContentAsString()).contains("AUTH_403", "client IP is not allowed");

        MockHttpServletRequest inside = post(API + "/test-email");
        inside.setRemoteAddr("10.2.3.4");
        assertThat(passes(filter, inside)).isTrue();

        MockHttpServletRequest otherRoute = get(API + "/reports");
        otherRoute.setRemoteAddr("203.0.113.9");
        assertThat(passes(filter, otherRoute)).isTrue();
    }

    @Test
    void allowListIsOffUnlessEnabled() throws Exception {
        TejasProperties props = TestSettings.properties();
        IpAllowListFilter filter = new IpAllowListFilter(props, new ClientIpResolver(props));
        MockHttpServletRequest request = get(API + "/smtp-status");
        request.setRemoteAddr("203.0.113.9");

        assertThat(passes(filter, request)).isTrue();
    }

    // ---- signed links ----

    @Test
    void downloadsNeedAValidSignedLink() throws Exception {
        ReportSigner signer = new ReportSigner(TestSettings.properties(), CLOCK);
        SignedLinkFilter filter = new SignedLinkFilter(signer);
        String path = API + "/reports/a.pdf";

        MockHttpServletResponse unsigned = run(filter, get(path));
        assertThat(unsigned.getStatus()).isEqualTo(401);
        assertThat(unsigned.getContentAsString()).contains("REPORT_LINK_REQUIRED_401");

        var params = org.springframework.web.util.UriComponentsBuilder.fromUriString(signer.sign(path)).build()
                .getQueryParams();
        MockHttpServletRequest signed = get(path);
        signed.setParameter("expires", params.getFirst("expires"));
        signed.setParameter("signature", params.getFirst("signature"));
        assertThat(passes(filter, signed)).isTrue();

        MockHttpServletRequest forged = get(API + "/reports/b.pdf");
        forged.setParameter("expires", params.getFirst("expires"));
        forged.setParameter("signature", params.getFirst("signature"));
        assertThat(run(filter, forged).getContentAsString()).contains("invalid report URL signature");

        assertThat(passes(filter, get(API + "/reports"))).isTrue();
    }

    // ---- rate limit ----

    @Test
    void reportEndpointsAreRateLimitedPerClientAndPath() throws Exception {
        TejasProperties props = TestSettings.properties();
        RateLimitFilter filter = new RateLimitFilter(props, new ClientIpResolver(props), CLOCK);

        assertThat(passes(filter, post(API + "/report-json"))).isTrue();
        assertThat(passes(filter, post(API + "/report-json"))).isTrue();
        MockHttpServletResponse limited = run(filter, post(API + "/report-json"));
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isEqualTo("60");
        assertThat(limited.getContentAsString()).contains("RATE_LIMITED");

        assertThat(passes(filter, post(API + "/report"))).isTrue();
        assertThat(passes(filter, get(API + "/reports"))).isTrue();
        assertThat(passes(filter, post(API + "/test-email"))).isTrue();
    }

    @Test
    void rateLimitCanBeSwitchedOff() throws Exception {
        TejasProperties props = TestSettings.properties(TestSettings.security(true, List.of()),
                new TejasProperties.RateLimit(false, 0, 0), List.of(), TestSettings.mail(false), "");
        RateLimitFilter filter = new RateLimitFilter(props, new ClientIpResolver(props), CLOCK);
        for (int i = 0; i < 5; i++) {
            assertThat(passes(filter, post(API + "/report"))).isTrue();
        }
    }

    // ---- helpers ----

    private static TejasProperties withSecurity(TejasProperties.Security security) {
        return TestSettings.properties(security, new TejasProperties.RateLimit(true, 60, 2), List.of(),
                TestSettings.mail(false), "");
    }

    private static MockHttpServletRequest get(String path) {
        return new MockHttpServletRequest("GET", path);
    }

    private static MockHttpServletRequest post(String path) {
        return new MockHttpServletRequest("POST", path);
    }

    private static boolean passes(OncePerRequestFilter filter, MockHttpServletRequest request)
            throws ServletException, IOException {
        MockFilterChain chain = new MockFilterChain();
        run(filter, request, chain);
        return chain.getRequest() != null;
    }

    private static MockHttpServletResponse run(OncePerRequestFilter filter, MockHttpServletRequest request)
            throws ServletException, IOException {
        return run(filter, request, new MockFilterChain());
    }

    private static MockHttpServletResponse run(OncePerRequestFilter filter, MockHttpServletRequest request,
                                               MockFilterChain chain) throws ServletException, IOException {
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }
}
