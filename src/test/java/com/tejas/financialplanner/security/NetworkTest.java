package com.tejas.financialplanner.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockHttpServletRequest;

class NetworkTest {

    private final IpRanges ranges = new IpRanges(List.of("10.0.0.0/8", "192.168.1.7", "2001:db8::/32",
            "172.16.0.0/12", "not-an-ip"));

    @ParameterizedTest
    @CsvSource({"10.1.2.3,true", "11.0.0.1,false", "192.168.1.7,true", "192.168.1.8,false",
        "2001:db8::1,true", "2001:db9::1,false", "172.31.255.255,true", "172.32.0.0,false",
        "::ffff:10.0.0.1,true", "example.com,false", "'',false"})
    void matchesAddressesAndRanges(String ip, boolean expected) {
        assertThat(ranges.contains(ip)).isEqualTo(expected);
    }

    @Test
    void emptyListMatchesNothing() {
        IpRanges none = new IpRanges(List.of());
        assertThat(none.isEmpty()).isTrue();
        assertThat(none.contains("10.0.0.1")).isFalse();
        assertThat(IpRanges.parse(null)).isNull();
    }

    @Test
    void forwardedHeaderIsIgnoredWithoutTrustedProxies() {
        ClientIpResolver resolver = resolver(List.of());
        assertThat(resolver.resolve(request("203.0.113.5", "198.51.100.1"))).isEqualTo("203.0.113.5");
    }

    @Test
    void forwardedHeaderIsIgnoredFromAnUntrustedPeer() {
        ClientIpResolver resolver = resolver(List.of("10.0.0.0/8"));
        assertThat(resolver.resolve(request("203.0.113.5", "198.51.100.1"))).isEqualTo("203.0.113.5");
    }

    @Test
    void rightMostUntrustedHopIsTheClient() {
        ClientIpResolver resolver = resolver(List.of("10.0.0.0/8"));

        // The left-most value is client-controlled and must not win.
        assertThat(resolver.resolve(request("10.0.0.2", "1.1.1.1, 198.51.100.1, 10.0.0.9")))
                .isEqualTo("198.51.100.1");
        assertThat(resolver.resolve(request("10.0.0.2", null))).isEqualTo("10.0.0.2");
        assertThat(resolver.resolve(request("10.0.0.2", "10.0.0.5, 10.0.0.6"))).isEqualTo("10.0.0.5");
        assertThat(resolver.resolve(request("10.0.0.2", "198.51.100.1, garbage"))).isEqualTo("10.0.0.2");
    }

    @Test
    void rateLimiterAllowsTheBurstThenRefillsOverTime() {
        MutableClock clock = new MutableClock();
        RateLimiter limiter = new RateLimiter(60, 2, clock);

        assertThat(limiter.allow("a")).isTrue();
        assertThat(limiter.allow("a")).isTrue();
        assertThat(limiter.allow("a")).isFalse();
        assertThat(limiter.allow("b")).isTrue();
        clock.advanceMillis(1000);
        assertThat(limiter.allow("a")).isTrue();
        assertThat(limiter.allow("a")).isFalse();
    }

    @Test
    void rateLimiterDropsIdleBuckets() {
        MutableClock clock = new MutableClock();
        RateLimiter limiter = new RateLimiter(60, 2, clock);
        limiter.allow("idle");
        clock.advanceMillis(RateLimiter.IDLE.toMillis() + 1);
        limiter.allow("active");

        assertThat(limiter.size()).isEqualTo(1);
    }

    static MockHttpServletRequest request(String peer, String forwarded) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tejas-financial-planner/report");
        request.setRemoteAddr(peer);
        if (forwarded != null) {
            request.addHeader("X-Forwarded-For", forwarded);
        }
        return request;
    }

    static ClientIpResolver resolver(List<String> proxies) {
        return new ClientIpResolver(TestSettings.properties(TestSettings.security(true, List.of()),
                new TejasProperties.RateLimit(true, 60, 2), proxies, TestSettings.mail(false), ""));
    }

    static final class MutableClock extends java.time.Clock {
        private long millis = 1_700_000_000_000L;

        void advanceMillis(long delta) {
            millis += delta;
        }

        @Override
        public long millis() {
            return millis;
        }

        @Override
        public java.time.Instant instant() {
            return java.time.Instant.ofEpochMilli(millis);
        }

        @Override
        public java.time.ZoneId getZone() {
            return java.time.ZoneOffset.UTC;
        }

        @Override
        public java.time.Clock withZone(java.time.ZoneId zone) {
            return this;
        }
    }
}
