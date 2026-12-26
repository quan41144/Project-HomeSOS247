package com.homesos247.common.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @Test
    void reusesValidIncomingTraceIdAndCleansMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        request.addHeader("X-Trace-Id", "trace_ABC-12345678");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInside = new AtomicReference<>();
        FilterChain chain = (req, res) -> mdcInside.set(MDC.get(TraceIdFilter.MDC_KEY));

        filter.doFilter(request, response, chain);

        assertEquals("trace_ABC-12345678", mdcInside.get());
        assertEquals("trace_ABC-12345678", response.getHeader("X-Trace-Id"));
        assertNull(MDC.get(TraceIdFilter.MDC_KEY));
    }

    @Test
    void generatesTraceIdWhenMissingOrInvalid() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/auth/me");
        request.addHeader("X-Trace-Id", "bad id\r\n");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> mdcInside = new AtomicReference<>();
        FilterChain chain = (req, res) -> mdcInside.set(MDC.get(TraceIdFilter.MDC_KEY));

        filter.doFilter(request, response, chain);

        String generated = response.getHeader("X-Trace-Id");
        assertNotNull(generated);
        assertTrue(generated.matches("[0-9a-f]{32}"));
        assertEquals(generated, mdcInside.get());
        assertNull(MDC.get(TraceIdFilter.MDC_KEY));
    }
}
