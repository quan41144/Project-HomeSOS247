package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** Endpoint nội bộ (Gateway chặn /internal/** từ ngoài; service yêu cầu X-Internal-Token). */
@RestController
@RequestMapping("/internal/payments")
public class InternalPaymentController {

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        return ApiResponse.ok("Skeleton payment internal endpoint", Map.of(
                "service", "payment-service",
                "status", "UP"
        ));
    }
}
