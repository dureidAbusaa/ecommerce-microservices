package com.ecommerce.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.*;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

class CorrelationPropagationTest {
    @AfterEach void clean() { MDC.clear(); }

    @Test void validIdsAreKeptAndUnsafeOnesReplaced() {
        assertEquals("abc-12345_X.9", CorrelationContext.validOrGenerate("abc-12345_X.9"));
        for (String bad : new String[] {null, "", "short", "has space in it 123", "line\nbreak12345", "x".repeat(65), "<script>alert(1)</script>"})
            assertTrue(CorrelationContext.validOrGenerate(bad).matches("[0-9a-f-]{36}"), "replaced: " + bad);
    }

    @Test void filterExposesIdDuringRequestEchoesItAndAlwaysCleansUp() throws Exception {
        var request = new MockHttpServletRequest(); request.addHeader(CorrelationContext.HEADER, "client-corr-0001");
        var response = new MockHttpServletResponse();
        var seen = new String[1];
        new CorrelationIdFilter().doFilter(request, response, new MockFilterChain() {
            @Override public void doFilter(jakarta.servlet.ServletRequest q, jakarta.servlet.ServletResponse r) { seen[0] = MDC.get("correlationId"); }
        });
        assertEquals("client-corr-0001", seen[0]);
        assertEquals("client-corr-0001", response.getHeader(CorrelationContext.HEADER));
        assertNull(MDC.get("correlationId"));
    }

    @Test void filterCleansUpWhenTheHandlerThrowsAndGeneratesIdWhenInvalid() {
        var request = new MockHttpServletRequest(); request.addHeader(CorrelationContext.HEADER, "bad value!");
        var response = new MockHttpServletResponse();
        assertThrows(IllegalStateException.class, () -> new CorrelationIdFilter().doFilter(request, response, new MockFilterChain() {
            @Override public void doFilter(jakarta.servlet.ServletRequest q, jakarta.servlet.ServletResponse r) { throw new IllegalStateException("boom"); }
        }));
        assertNull(MDC.get("correlationId"));
        assertNotEquals("bad value!", response.getHeader(CorrelationContext.HEADER));
    }

    @Test void scopesRestorePreviousValues() {
        MDC.put("correlationId", "outer-0001");
        try (var ignored = CorrelationContext.open(Map.of("correlationId", "inner-0001", "orderId", "o1"))) {
            assertEquals("inner-0001", MDC.get("correlationId"));
        }
        assertEquals("outer-0001", MDC.get("correlationId"));
        assertNull(MDC.get("orderId"));
    }

    @Test void taskDecoratorPropagatesToWorkerAndDoesNotLeakIntoReusedThread() throws Exception {
        var pool = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new LinkedBlockingQueue<>());
        var decorator = new ContextPropagatingTaskDecorator();
        MDC.put("correlationId", "request-A-0001");
        var inside = new String[1];
        pool.submit(decorator.decorate(() -> inside[0] = MDC.get("correlationId"))).get();
        MDC.clear();
        var afterwards = new String[] {"unset"};
        pool.submit(decorator.decorate(() -> afterwards[0] = MDC.get("correlationId"))).get();   // submitted with no context
        var plain = new String[] {"unset"};
        pool.submit(() -> plain[0] = MDC.get("correlationId")).get();                           // same worker thread, undecorated
        pool.shutdown();
        assertEquals("request-A-0001", inside[0]);
        assertNull(afterwards[0]);
        assertNull(plain[0]);
    }
}
