package com.tejas.financialplanner.security;

import com.tejas.financialplanner.config.TejasProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

/**
 * Works out the client IP for rate limiting and the IP allow-list.
 * X-Forwarded-For is used only when the direct peer is a trusted proxy, and
 * then the right-most address that is not a trusted proxy is taken, so a
 * client cannot choose its own IP by sending the header.
 */
@Component
public class ClientIpResolver {

    private final IpRanges trustedProxies;

    public ClientIpResolver(TejasProperties properties) {
        this.trustedProxies = new IpRanges(properties.network().trustedProxies());
    }

    public String resolve(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (trustedProxies.isEmpty() || !trustedProxies.contains(peer) || forwarded == null || forwarded.isBlank()) {
            return peer;
        }
        String[] hops = forwarded.split(",");
        String candidate = peer;
        for (int i = hops.length - 1; i >= 0; i--) {
            String hop = hops[i].trim();
            if (IpRanges.parse(hop) == null) {
                // A malformed entry ends the trusted chain.
                return candidate;
            }
            candidate = hop;
            if (!trustedProxies.contains(hop)) {
                return hop;
            }
        }
        return candidate;
    }
}
