package com.ecommerce.gateway.filter;

import com.ecommerce.logging.CorrelationContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.util.context.Context;

import java.util.concurrent.TimeUnit;

/**
 * Edge filter: accepts or creates X-Correlation-ID, forwards it to the downstream service, echoes it on the response
 * and carries it in the Reactor Context (the MDC is thread-bound and unusable across reactive operators, so it is only
 * opened around the log statement itself).
 */
@Component
public class RequestLoggingFilter implements GlobalFilter, Ordered {
    public static final String CONTEXT_KEY = CorrelationContext.CORRELATION_ID;
    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        long startedAt = System.nanoTime();
        String correlationId = CorrelationContext.validOrGenerate(
                exchange.getRequest().getHeaders().getFirst(CorrelationContext.HEADER));
        // Replace (not append) just before commit so the downstream service's echo does not create a duplicate header.
        exchange.getResponse().beforeCommit(() -> {
            exchange.getResponse().getHeaders().set(CorrelationContext.HEADER, correlationId);
            return Mono.empty();
        });
        var forwarded = exchange.mutate()
                .request(request -> request.headers(headers -> headers.set(CorrelationContext.HEADER, correlationId)))
                .build();
        return chain.filter(forwarded)
                .contextWrite(Context.of(CONTEXT_KEY, correlationId))
                .doFinally(signal -> {
                    var request = exchange.getRequest();
                    var status = exchange.getResponse().getStatusCode();
                    long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
                    try (var ignored = CorrelationContext.open(correlationId)) {
                        log.info("Gateway request method={} path={} status={} durationMs={}",
                                request.getMethod(), request.getPath().value(), status == null ? "UNKNOWN" : status.value(), durationMs);
                    }
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }
}
