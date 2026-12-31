package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.common.dto.PageResponse;
import com.homesos247.payment.domain.entity.ReconciliationRun;
import com.homesos247.payment.domain.enums.PaymentTypes.MatchStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.domain.enums.PaymentTypes.TriggerSource;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import com.homesos247.payment.dto.PaymentDtos.BankTransferResponse;
import com.homesos247.payment.dto.PaymentDtos.ChargeResponse;
import com.homesos247.payment.dto.PaymentDtos.OutboxEventResponse;
import com.homesos247.payment.dto.PaymentDtos.PaymentResponse;
import com.homesos247.payment.dto.PaymentDtos.ReconciliationResponse;
import com.homesos247.payment.dto.PaymentDtos.ResolveUnmatchedRequest;
import com.homesos247.payment.dto.PaymentDtos.UnmatchedTransferResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletPayRequest;
import com.homesos247.payment.dto.PaymentDtos.WebhookEventResponse;
import com.homesos247.payment.service.AdminAuditService;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import com.homesos247.payment.service.OutboxService;
import com.homesos247.payment.service.PaymentService;
import com.homesos247.payment.service.ReconciliationService;
import com.homesos247.payment.service.UnmatchedService;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;
    private final UnmatchedService unmatchedService;
    private final ReconciliationService reconciliationService;
    private final OutboxService outboxService;
    private final AdminAuditService adminAuditService;

    public PaymentController(
            PaymentService paymentService,
            UnmatchedService unmatchedService,
            ReconciliationService reconciliationService,
            OutboxService outboxService,
            AdminAuditService adminAuditService
    ) {
        this.paymentService = paymentService;
        this.unmatchedService = unmatchedService;
        this.reconciliationService = reconciliationService;
        this.outboxService = outboxService;
        this.adminAuditService = adminAuditService;
    }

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

    @PostMapping("/wallet/pay")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<ChargeResponse>> payWithWallet(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody WalletPayRequest request
    ) {
        IdempotentResult<ChargeResponse> result =
                paymentService.payWalletPublic(UUID.fromString(auth.getName()), request, idempotencyKey);
        return ResponseEntity.ok()
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(ApiResponse.ok("Thanh toán bằng ví thành công", result.value()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ApiResponse<PaymentResponse> getPayment(
            Authentication auth,
            @PathVariable UUID id
    ) {
        String role = auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
                .filter("ADMIN"::equals)
                .findFirst()
                .orElse("CUSTOMER");
        return ApiResponse.ok("OK", paymentService.getPaymentForUser(id, UUID.fromString(auth.getName()), role));
    }

    @GetMapping("/admin/unmatched-transfers")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<UnmatchedTransferResponse>> listUnmatched(
            @RequestParam(required = false) UnmatchedStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok("OK", unmatchedService.list(status, page, size));
    }

    @PostMapping("/admin/unmatched-transfers/{id}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<UnmatchedTransferResponse> resolveUnmatched(
            Authentication auth,
            @PathVariable UUID id,
            @Valid @RequestBody ResolveUnmatchedRequest request
    ) {
        return ApiResponse.ok("Đã cập nhật giao dịch chưa khớp",
                unmatchedService.resolve(id, request, UUID.fromString(auth.getName())));
    }

    @PostMapping("/admin/reconciliation/run")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<ReconciliationResponse> runReconciliation(Authentication auth) {
        return ApiResponse.ok("Đối soát hoàn tất",
                reconciliationService.run(UUID.fromString(auth.getName()), TriggerSource.MANUAL));
    }

    @GetMapping("/admin/reconciliation/runs")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<ReconciliationRun>> recentReconciliations() {
        return ApiResponse.ok("OK", reconciliationService.recentRuns());
    }

    @GetMapping("/admin/outbox")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<OutboxEventResponse>> listOutbox(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        int safeSize = size <= 0 ? 20 : Math.min(size, 100);
        var result = outboxService.list(PageRequest.of(Math.max(0, page), safeSize));
        List<OutboxEventResponse> content = result.getContent().stream()
                .map(e -> new OutboxEventResponse(
                        e.getId(), e.getAggregateType(), e.getAggregateId(), e.getEventType(),
                        e.getPayload(), e.getStatus().name(), e.getRetryCount(),
                        e.getCreatedAt(), e.getPublishedAt()))
                .toList();
        return ApiResponse.ok("OK", PageResponse.of(
                content, result.getNumber(), result.getSize(), result.getTotalElements()));
    }

    @PostMapping("/admin/outbox/publish")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Integer>> publishOutbox() {
        return ApiResponse.ok("Đã phát sự kiện outbox", Map.of("published", outboxService.publishPending()));
    }

    @GetMapping("/admin/bank-transfers")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<BankTransferResponse>> listBankTransfers(
            @RequestParam(required = false) Provider provider,
            @RequestParam(required = false) MatchStatus matchStatus,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok("OK", adminAuditService.listBankTransfers(provider, matchStatus, page, size));
    }

    @GetMapping("/admin/bank-transfers/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<BankTransferResponse> getBankTransfer(@PathVariable UUID id) {
        return ApiResponse.ok("OK", adminAuditService.getBankTransfer(id));
    }

    @GetMapping("/admin/webhook-events")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<WebhookEventResponse>> listWebhookEvents(
            @RequestParam(required = false) Provider provider,
            @RequestParam(required = false) String providerTxId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok("OK", adminAuditService.listWebhookEvents(provider, providerTxId, page, size));
    }

    @GetMapping("/admin/webhook-events/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<WebhookEventResponse> getWebhookEvent(@PathVariable UUID id) {
        return ApiResponse.ok("OK", adminAuditService.getWebhookEvent(id));
    }
}
