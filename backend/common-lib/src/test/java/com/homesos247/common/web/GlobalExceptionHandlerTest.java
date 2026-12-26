package com.homesos247.common.web;

import com.homesos247.common.dto.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsResponseStatusExceptionToErrorCode() {
        ResponseEntity<ApiResponse<Void>> res = handler.handleStatus(
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy"));
        assertEquals(HttpStatus.NOT_FOUND, res.getStatusCode());
        assertNotNull(res.getBody());
        assertFalse(res.getBody().success());
        assertEquals("NOT_FOUND", res.getBody().errorCode());
        assertEquals("Không tìm thấy", res.getBody().message());
    }

    @Test
    void mapsIllegalArgumentAndUploadLimit() {
        ResponseEntity<ApiResponse<Void>> bad = handler.handleBadRequest(new IllegalArgumentException("bad"));
        assertEquals(HttpStatus.BAD_REQUEST, bad.getStatusCode());
        assertEquals("BAD_REQUEST", bad.getBody().errorCode());

        ResponseEntity<ApiResponse<Void>> tooLarge = handler.handleBadRequest(
                new MaxUploadSizeExceededException(6 * 1024 * 1024));
        assertEquals(HttpStatus.BAD_REQUEST, tooLarge.getStatusCode());
        assertEquals("PAYLOAD_TOO_LARGE", tooLarge.getBody().errorCode());
    }

    @Test
    void mapsValidationErrorsIntoMessage() throws Exception {
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new FormDto(), "target");
        binding.rejectValue("phoneNumber", "NotBlank", "Số điện thoại bắt buộc");
        Method method = GlobalExceptionHandlerTest.class.getDeclaredMethod("sample", String.class);
        MethodParameter param = new MethodParameter(method, 0);
        MethodArgumentNotValidException ex = new MethodArgumentNotValidException(param, binding);

        ResponseEntity<ApiResponse<Void>> res = handler.handleValidation(ex);
        assertEquals(HttpStatus.BAD_REQUEST, res.getStatusCode());
        assertEquals("VALIDATION_ERROR", res.getBody().errorCode());
        assertTrue(res.getBody().message().contains("Số điện thoại bắt buộc"));
    }

    @Test
    void mapsSecurityAndConflictAndFallbackExceptions() {
        ResponseEntity<ApiResponse<Void>> unauthorized = handler.handleUnauthorized(new BadCredentialsException("x"));
        assertEquals(HttpStatus.UNAUTHORIZED, unauthorized.getStatusCode());
        assertEquals("UNAUTHORIZED", unauthorized.getBody().errorCode());

        ResponseEntity<ApiResponse<Void>> forbidden = handler.handleAccessDenied(new AccessDeniedException("x"));
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());
        assertEquals("FORBIDDEN", forbidden.getBody().errorCode());

        ResponseEntity<ApiResponse<Void>> conflict = handler.handleConflict(
                new DataIntegrityViolationException("duplicate"));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
        assertEquals("DATA_CONFLICT", conflict.getBody().errorCode());

        ResponseEntity<ApiResponse<Void>> unexpected = handler.handleUnexpected(
                new IllegalStateException("boom"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, unexpected.getStatusCode());
        assertEquals("INTERNAL_ERROR", unexpected.getBody().errorCode());
    }

    @SuppressWarnings("unused")
    private void sample(String phoneNumber) {
    }

    static class FormDto {
        private String phoneNumber;

        public String getPhoneNumber() {
            return phoneNumber;
        }

        public void setPhoneNumber(String phoneNumber) {
            this.phoneNumber = phoneNumber;
        }
    }
}
