package com.homesos247.common.web;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
    BAD_REQUEST("BAD_REQUEST", HttpStatus.BAD_REQUEST, "Yêu cầu không hợp lệ"),
    VALIDATION_ERROR("VALIDATION_ERROR", HttpStatus.BAD_REQUEST, "Dữ liệu đầu vào không hợp lệ"),
    UNAUTHORIZED("UNAUTHORIZED", HttpStatus.UNAUTHORIZED, "Chưa xác thực"),
    FORBIDDEN("FORBIDDEN", HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này"),
    FORBIDDEN_BYPASS("FORBIDDEN_BYPASS", HttpStatus.FORBIDDEN, "Missing or invalid X-Internal-Token"),
    NOT_FOUND("NOT_FOUND", HttpStatus.NOT_FOUND, "Không tìm thấy tài nguyên"),
    CONFLICT("CONFLICT", HttpStatus.CONFLICT, "Dữ liệu xung đột"),
    DATA_CONFLICT("DATA_CONFLICT", HttpStatus.CONFLICT, "Dữ liệu bị trùng hoặc vi phạm ràng buộc hệ thống"),
    PAYLOAD_TOO_LARGE("PAYLOAD_TOO_LARGE", HttpStatus.BAD_REQUEST, "Dung lượng tệp tải lên vượt quá giới hạn 5 MB"),
    RATE_LIMITED("RATE_LIMITED", HttpStatus.TOO_MANY_REQUESTS, "Too many requests"),
    INTERNAL_ERROR("INTERNAL_ERROR", HttpStatus.INTERNAL_SERVER_ERROR, "Lỗi hệ thống");

    private final String code;
    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(String code, HttpStatus status, String defaultMessage) {
        this.code = code;
        this.status = status;
        this.defaultMessage = defaultMessage;
    }

    public String code() { return code; }
    public HttpStatus status() { return status; }
    public String defaultMessage() { return defaultMessage; }

    public static ErrorCode fromHttpStatus(HttpStatus status) {
        if (status == null) return INTERNAL_ERROR;
        return switch (status) {
            case BAD_REQUEST -> BAD_REQUEST;
            case UNAUTHORIZED -> UNAUTHORIZED;
            case FORBIDDEN -> FORBIDDEN;
            case NOT_FOUND -> NOT_FOUND;
            case CONFLICT -> CONFLICT;
            case TOO_MANY_REQUESTS -> RATE_LIMITED;
            case INTERNAL_SERVER_ERROR -> INTERNAL_ERROR;
            default -> status.is4xxClientError() ? BAD_REQUEST : INTERNAL_ERROR;
        };
    }
}
