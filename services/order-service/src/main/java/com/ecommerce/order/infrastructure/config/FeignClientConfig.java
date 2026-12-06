package com.ecommerce.order.infrastructure.config;

import feign.Retryer;
import org.springframework.context.annotation.Bean;

public class FeignClientConfig {
    /** Propagates the current correlation id to inventory/payment calls (also used by recovery threads, which set the MDC explicitly). */
    @Bean
    public feign.RequestInterceptor correlationIdInterceptor() {
        return template -> {
            String id = com.ecommerce.logging.CorrelationContext.current();
            if (id != null) template.header(com.ecommerce.logging.CorrelationContext.HEADER, id);
        };
    }

    @Bean
    Retryer retryer() {
        // State-changing calls are not safe to repeat without distributed idempotency.
        return Retryer.NEVER_RETRY;
    }
}
