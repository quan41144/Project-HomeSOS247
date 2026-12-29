package com.homesos247.payment.config;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.common.web.ErrorCode;
import com.homesos247.payment.exception.PaymentException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.time.Instant;

@RestControllerAdvice
public class GlobalExceptionHandler extends com.homesos247.common.web.GlobalExceptionHandler {

    @ExceptionHandler(PaymentException.class)
    public ResponseEntity<ApiResponse<Object>> handlePayment(PaymentException ex) {
        ApiResponse<Object> body = new ApiResponse<>(
                false,
                ex.getMessage(),
                ex.getErrorCode(),
                ex.getDetails(),
                Instant.now()
        );
        return ResponseEntity.status(ex.getStatus()).body(body);
    }

    @ExceptionHandler({ServletRequestBindingException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiResponse<Void>> handleBadBinding(Exception ex) {
        String message = ex instanceof ServletRequestBindingException
                ? "Thiếu hoặc sai định dạng tham số/header bắt buộc"
                : "Dữ liệu gửi lên không hợp lệ";
        return ResponseEntity.badRequest()
                .body(ApiResponse.error(ErrorCode.VALIDATION_ERROR.code(), message));
    }

    @ExceptionHandler(PaymentAccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handlePaymentAccessDenied(PaymentAccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(ApiResponse.error(ErrorCode.FORBIDDEN.code(), ex.getMessage()));
    }

    public static class PaymentAccessDeniedException extends RuntimeException {
        public PaymentAccessDeniedException(String message) {
            super(message);
        }
    }
}
