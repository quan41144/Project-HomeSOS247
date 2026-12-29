package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.payment.dto.PaymentDtos.WebhookResponse;
import com.homesos247.payment.service.WebhookService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Webhook công khai từ payOS/SePay qua Gateway (Gateway gắn X-Internal-Token, strip X-User-*).
 * Service tự xác thực chữ ký/HMAC; luôn trả 200 cho giao dịch hợp lệ kể cả unmatched/duplicate
 * để provider không retry dồn dập.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookController {

    private final WebhookService webhookService;

    public WebhookController(WebhookService webhookService) {
        this.webhookService = webhookService;
    }

    @PostMapping("/{provider}")
    public ApiResponse<WebhookResponse> receive(
            @PathVariable String provider,
            HttpServletRequest request,
            @RequestBody(required = false) String rawBody
    ) {
        Map<String, String> headers = new LinkedHashMap<>();
        var names = request.getHeaderNames();
        while (names.hasMoreElements()) {
            String name = names.nextElement();
            headers.put(name, request.getHeader(name));
        }
        WebhookResponse response = webhookService.process(provider, headers, rawBody);
        return ApiResponse.ok(response.message(), response);
    }
}
