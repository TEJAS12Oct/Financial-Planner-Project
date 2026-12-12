package com.tejas.financialplanner.security;

import com.tejas.financialplanner.config.TejasProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Requires the X-API-Key header on every /api route except signed report
 * downloads.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 40)
public class ApiKeyFilter extends OncePerRequestFilter {

    static final String HEADER = "X-API-Key";
    static final String CODE = "AUTH_401";
    static final String MESSAGE = "invalid or missing API key";

    private final boolean enabled;
    private final byte[] apiKey;

    public ApiKeyFilter(TejasProperties properties) {
        TejasProperties.Security security = properties.security();
        this.enabled = security.enabled();
        this.apiKey = security.apiKey() == null ? new byte[0]
                : security.apiKey().trim().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = ApiPaths.path(request);
        boolean api = path.equals(ApiPaths.API) || path.startsWith(ApiPaths.API + "/");
        return !enabled || !api || ApiPaths.isSignedDownload(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String provided = request.getHeader(HEADER);
        byte[] given = provided == null ? new byte[0] : provided.trim().getBytes(StandardCharsets.UTF_8);
        if (apiKey.length == 0 || !MessageDigest.isEqual(apiKey, given)) {
            ErrorResponses.write(response, HttpServletResponse.SC_UNAUTHORIZED, CODE, MESSAGE);
            return;
        }
        chain.doFilter(request, response);
    }
}
