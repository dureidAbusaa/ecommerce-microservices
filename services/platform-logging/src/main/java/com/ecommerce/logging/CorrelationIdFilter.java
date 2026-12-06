package com.ecommerce.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Accepts or creates X-Correlation-ID, exposes it in the MDC and the response, and always cleans up. */
public class CorrelationIdFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String id = CorrelationContext.validOrGenerate(request.getHeader(CorrelationContext.HEADER));
        response.setHeader(CorrelationContext.HEADER, id);
        try (var ignored = CorrelationContext.open(id)) {
            chain.doFilter(request, response);
        }
    }
}
