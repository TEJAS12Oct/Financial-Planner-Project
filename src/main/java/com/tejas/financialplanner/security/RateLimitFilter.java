package com.tejas.financialplanner.security;

import com.tejas.financialplanner.config.TejasProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Limits the report-generation endpoints per client IP, method and path. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 60)
public class RateLimitFilter extends OncePerRequestFilter {

    static final String CODE = "RATE_LIMITED";
    static final String MESSAGE = "too many report requests; please try again later";

    private final boolean enabled;
    private final RateLimiter limiter;
    private final ClientIpResolver clientIp;

    public RateLimitFilter(TejasProperties properties, ClientIpResolver clientIp, Clock clock) {
        TejasProperties.RateLimit config = properties.rateLimit();
        this.enabled = config.enabled();
        this.limiter = new RateLimiter(config.requestsPerMinute(), config.burst(), clock);
        this.clientIp = clientIp;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !"POST".equals(request.getMethod()) || !ApiPaths.RATE_LIMITED.contains(ApiPaths.path(request));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String key = clientIp.resolve(request) + "|" + request.getMethod() + "|" + ApiPaths.path(request);
        if (!limiter.allow(key)) {
            response.setHeader("Retry-After", "60");
            ErrorResponses.write(response, 429, CODE, MESSAGE);
            return;
        }
        chain.doFilter(request, response);
    }
}
