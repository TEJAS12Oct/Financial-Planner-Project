package com.tejas.financialplanner.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Report downloads need a valid, unexpired signed link. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 50)
public class SignedLinkFilter extends OncePerRequestFilter {

    private final ReportSigner signer;

    public SignedLinkFilter(ReportSigner signer) {
        this.signer = signer;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !signer.enabled() || !ApiPaths.isSignedDownload(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        ReportSigner.Failure failure = signer.validate(request.getRequestURI(), request.getParameter("expires"),
                request.getParameter("signature"));
        if (failure != null) {
            ErrorResponses.write(response, HttpServletResponse.SC_UNAUTHORIZED, failure.code(), failure.message());
            return;
        }
        chain.doFilter(request, response);
    }
}
