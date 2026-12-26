package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping(
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader(value = "X-User-Role", defaultValue = "UNKNOWN") String role) {
        return ApiResponse.ok("OK", Map.of(
                "service", "payment-service",
                "status", "UP",
                "userId", userId,
                "role", role
        ));
    }
}
