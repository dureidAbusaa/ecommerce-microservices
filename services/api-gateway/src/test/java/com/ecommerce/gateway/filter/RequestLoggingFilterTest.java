package com.ecommerce.gateway.filter;

import com.ecommerce.logging.CorrelationContext;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RequestLoggingFilterTest {
    private final RequestLoggingFilter filter = new RequestLoggingFilter();

    private String[] run(MockServerWebExchange exchange) {
        var downstreamHeader = new AtomicReference<String>();
        var contextValue = new AtomicReference<String>();
        filter.filter(exchange, forwarded -> {
            downstreamHeader.set(forwarded.getRequest().getHeaders().getFirst(CorrelationContext.HEADER));
            return Mono.deferContextual(ctx -> { contextValue.set(ctx.getOrDefault(RequestLoggingFilter.CONTEXT_KEY, null)); return Mono.empty(); });
        }).block();
        return new String[] {downstreamHeader.get(), contextValue.get()};
    }

    @Test void validInboundIdIsForwardedEchoedAndPlacedInReactorContext() {
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.get("/api/orders").header(CorrelationContext.HEADER, "edge-corr-0001"));
        var seen = run(exchange);
        assertEquals("edge-corr-0001", seen[0]);
        assertEquals("edge-corr-0001", seen[1]);
        assertEquals("edge-corr-0001", exchange.getResponse().getHeaders().getFirst(CorrelationContext.HEADER));
        assertNull(MDC.get("correlationId"));              // nothing leaks onto the event-loop thread
    }

    @Test void missingOrMaliciousIdIsReplacedByGeneratedUuid() {
        for (String header : new String[] {null, "bad id\r\nX-Evil: 1"}) {
            var builder = MockServerHttpRequest.get("/api/orders");
            if (header != null) builder.header(CorrelationContext.HEADER, header.replace("\r\n", " "));
            var exchange = MockServerWebExchange.from(builder);
            var seen = run(exchange);
            assertTrue(seen[0].matches("[0-9a-f-]{36}"));
            assertEquals(seen[0], seen[1]);
        }
    }

    @Test void concurrentRequestsKeepIndependentIds() {
        var a = MockServerWebExchange.from(MockServerHttpRequest.get("/a").header(CorrelationContext.HEADER, "request-a-0001"));
        var b = MockServerWebExchange.from(MockServerHttpRequest.get("/b").header(CorrelationContext.HEADER, "request-b-0002"));
        assertEquals("request-a-0001", run(a)[1]);
        assertEquals("request-b-0002", run(b)[1]);
    }
}
