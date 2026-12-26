package com.homesos247.common.web;

import com.homesos247.common.dto.PageResponse;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ErrorCodeAndPageResponseTest {

    @Test
    void pageResponseCalculatesTotalPages() {
        PageResponse<String> page = PageResponse.of(List.of("a", "b"), 1, 10, 23);
        assertEquals(3, page.totalPages());
        assertEquals(1, page.page());
        assertEquals("a", page.content().get(0));
    }

    @Test
    void pageResponseHandlesEmptyAndZeroSize() {
        PageResponse<String> empty = PageResponse.of(null, -1, 0, 0);
        assertTrue(empty.content().isEmpty());
        assertEquals(0, empty.page());
        assertEquals(1, empty.size());
        assertEquals(0, empty.totalPages());
    }

    @Test
    void errorCodeMapsHttpStatus() {
        assertEquals(ErrorCode.UNAUTHORIZED, ErrorCode.fromHttpStatus(HttpStatus.UNAUTHORIZED));
        assertEquals(ErrorCode.RATE_LIMITED, ErrorCode.fromHttpStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertEquals(ErrorCode.BAD_REQUEST, ErrorCode.fromHttpStatus(HttpStatus.UNPROCESSABLE_ENTITY));
        assertEquals(ErrorCode.INTERNAL_ERROR, ErrorCode.fromHttpStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertEquals(ErrorCode.INTERNAL_ERROR, ErrorCode.fromHttpStatus(null));
    }
}
