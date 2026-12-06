package com.ecommerce.inventory.infrastructure.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@ConditionalOnProperty(name = "app.instance-header.enabled", havingValue = "true")
public class InstanceIdResponseFilter extends OncePerRequestFilter {
    private final String instanceId;

    public InstanceIdResponseFilter(@Value("${eureka.instance.instance-id}") String instanceId) {
        this.instanceId = instanceId;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        // Opt-in diagnostic only; business consistency never depends on a particular instance.
        response.setHeader("X-Service-Instance", instanceId);
        filterChain.doFilter(request, response);
    }
}
