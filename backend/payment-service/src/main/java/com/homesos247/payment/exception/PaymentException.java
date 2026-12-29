package com.homesos247.payment.exception;

import org.springframework.http.HttpStatus;

public class PaymentException extends RuntimeException {

    private final String errorCode;
    private final HttpStatus status;
    private final Object details;

    public PaymentException(String errorCode, HttpStatus status, String message) {
        this(errorCode, status, message, null);
    }

    public PaymentException(String errorCode, HttpStatus status, String message, Object details) {
        super(message);
        this.errorCode = errorCode;
        this.status = status;
        this.details = details;
    }

    public String getErrorCode() { return errorCode; }
    public HttpStatus getStatus() { return status; }
    public Object getDetails() { return details; }

    public static PaymentException badRequest(String code, String message) {
        return new PaymentException(code, HttpStatus.BAD_REQUEST, message);
    }

    public static PaymentException notFound(String code, String message) {
        return new PaymentException(code, HttpStatus.NOT_FOUND, message);
    }

    public static PaymentException conflict(String code, String message, Object details) {
        return new PaymentException(code, HttpStatus.CONFLICT, message, details);
    }

    public static PaymentException unauthorized(String code, String message) {
        return new PaymentException(code, HttpStatus.UNAUTHORIZED, message);
    }

    public static PaymentException forbidden(String code, String message) {
        return new PaymentException(code, HttpStatus.FORBIDDEN, message);
    }
}
