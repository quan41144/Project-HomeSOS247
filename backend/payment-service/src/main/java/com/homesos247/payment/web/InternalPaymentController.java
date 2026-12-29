package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.payment.dto.PaymentDtos.ChargeRequest;
import com.homesos247.payment.dto.PaymentDtos.ChargeResponse;
import com.homesos247.payment.dto.PaymentDtos.PaymentResponse;
import com.homesos247.payment.dto.PaymentDtos.RefundRequest;
import com.homesos247.payment.dto.PaymentDtos.RefundResponse;
import com.homesos247.payment.dto.PaymentDtos.SimulateWebhookRequest;
import com.homesos247.payment.dto.PaymentDtos.WebhookResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.service.IdempotencyService;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import com.homesos247.payment.service.PaymentService;
import com.homesos247.payment.service.WebhookService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Endpoint nội bộ (Gateway chặn /internal/** từ ngoài; service yêu cầu X-Internal-Token). */
@RestController
@RequestMapping("/internal/payments")
public class InternalPaymentController {

    private final PaymentService paymentService;
    private final IdempotencyService idempotencyService;
    private final WebhookService webhookService;

    public InternalPaymentController(
            PaymentService paymentService,
            IdempotencyService idempotencyService,
            WebhookService webhookService
    ) {
        this.paymentService = paymentService;
        this.idempotencyService = idempotencyService;
        this.webhookService = webhookService;
    }

    @GetMapping("/ping")
    public ApiResponse<Map<String, Object>> ping() {
        return ApiResponse.ok("Skeleton payment internal endpoint", Map.of(
                "service", "payment-service",
                "status", "UP"
        ));
    }

    @PostMapping("/charge")
    public ResponseEntity<ApiResponse<ChargeResponse>> charge(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody ChargeRequest request
    ) {
        IdempotentResult<ChargeResponse> result = paymentService.chargeInternal(request, idempotencyKey);
        return ResponseEntity.ok()
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(ApiResponse.ok("OK", result.value()));
    }

    @PostMapping("/refund")
    public ResponseEntity<ApiResponse<RefundResponse>> refund(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RefundRequest request
    ) {
        IdempotentResult<RefundResponse> result = paymentService.refundInternal(request, idempotencyKey);
        return ResponseEntity.ok()
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(ApiResponse.ok("Hoàn tiền thành công", result.value()));
    }

    @GetMapping("/{id}")
    public ApiResponse<PaymentResponse> getPayment(@PathVariable UUID id) {
        return ApiResponse.ok("OK", paymentService.getPaymentInternal(id));
    }

    @GetMapping("/by-idempotency-key/{key}")
    public ApiResponse<Object> findByIdempotencyKey(
            @PathVariable String key,
            @RequestParam String scope
    ) {
        Object value = idempotencyService.findReplayValue(scope, key)
                .orElseThrow(() -> PaymentException.notFound("IDEMPOTENCY_NOT_FOUND",
                        "Không tìm thấy kết quả idempotency cho key đã cho"));
        return ApiResponse.ok("OK", value);
    }

    @PostMapping("/webhooks/simulate")
    public ApiResponse<WebhookResponse> simulateWebhook(@Valid @RequestBody SimulateWebhookRequest request) {
        return ApiResponse.ok("Đã giả lập webhook", webhookService.simulate(request));
    }
}
