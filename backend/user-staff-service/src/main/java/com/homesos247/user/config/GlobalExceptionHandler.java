package com.homesos247.user.config;

import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Giữ bean advice trong package scan của user-staff, dùng chung logic chuẩn hóa
 * ApiResponse/ErrorCode từ common-lib.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends com.homesos247.common.web.GlobalExceptionHandler {
}
