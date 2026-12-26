package com.homesos247.commerce.web;

import com.homesos247.common.dto.ApiResponse;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Endpoint nội bộ (Gateway chặn /internal/** từ ngoài; service yêu cầu X-Internal-Token). */
@RestController
@RequestMapping("/internal/catalog")
public class InternalCatalogController {

    @PostMapping("/verify-items")
    public ApiResponse<Map<String, Object>> verifyItems(@RequestBody(required = false) Map<String, Object> payload) {
        int itemCount = payload != null && payload.get("items") instanceof List<?> items ? items.size() : 0;
        return ApiResponse.ok("Skeleton verify-items", Map.of(
                "accepted", true,
                "itemCount", itemCount
        ));
    }
}
