package com.tejas.financialplanner.security;

import com.tejas.financialplanner.config.TejasProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Restricts the SMTP diagnostics endpoints to the configured IPs. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 30)
public class IpAllowListFilter extends OncePerRequestFilter {

    static final String CODE = "AUTH_403";
    static final String MESSAGE = "client IP is not allowed";
    private static final Logger LOG = LoggerFactory.getLogger(IpAllowListFilter.class);

    private final boolean active;
    private final IpRanges allowed;
    private final ClientIpResolver clientIp;

    public IpAllowListFilter(TejasProperties properties, ClientIpResolver clientIp) {
        TejasProperties.Security security = properties.security();
        this.active = security.enabled() && security.ipWhitelistEnabled();
        this.allowed = new IpRanges(security.ipWhitelist());
        this.clientIp = clientIp;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = ApiPaths.path(request);
        return !active || !(ApiPaths.SMTP_STATUS.equals(path) || ApiPaths.TEST_EMAIL.equals(path));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!allowed.contains(clientIp.resolve(request))) {
            // The client IP is personal data, so it is not logged.
            LOG.warn("request from a client IP outside the allow-list was rejected");
            ErrorResponses.write(response, HttpServletResponse.SC_FORBIDDEN, CODE, MESSAGE);
            return;
        }
        chain.doFilter(request, response);
    }
}
