package com.homesos247.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;

class SecurityErrorResponseWriterTest {

    @Test
    void writesUnauthorizedJsonUtf8() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        SecurityErrorResponseWriter.writeUnauthorized(response);
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/json"));
        assertTrue(response.getContentAsString().contains("\"errorCode\":\"UNAUTHORIZED\""));
        assertTrue(response.getContentAsString().contains("\"success\":false"));
    }

    @Test
    void writesForbiddenJsonUtf8() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        SecurityErrorResponseWriter.writeForbidden(response);
        assertEquals(403, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"errorCode\":\"FORBIDDEN\""));
    }
}
