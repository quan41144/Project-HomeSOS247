package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.common.dto.PageResponse;
import com.homesos247.payment.dto.PaymentDtos.AdminCreditRequest;
import com.homesos247.payment.dto.PaymentDtos.AdminCreditResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletTransactionResponse;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import com.homesos247.payment.service.WalletService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallets")
public class WalletController {

    private final WalletService walletService;

    public WalletController(WalletService walletService) {
        this.walletService = walletService;
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ApiResponse<WalletResponse> myWallet(Authentication auth) {
        return ApiResponse.ok("OK", walletService.getOrCreateWallet(UUID.fromString(auth.getName())));
    }

    @GetMapping("/me/transactions")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ApiResponse<PageResponse<WalletTransactionResponse>> myTransactions(
            Authentication auth,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok("OK", walletService.listMyTransactions(UUID.fromString(auth.getName()), page, size));
    }

    @GetMapping("/{userId}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<WalletResponse> walletOfUser(@PathVariable UUID userId) {
        return ApiResponse.ok("OK", walletService.getOrCreateWallet(userId));
    }

    @GetMapping("/{userId}/transactions")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<PageResponse<WalletTransactionResponse>> userTransactions(
            @PathVariable UUID userId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok("OK", walletService.listUserTransactions(userId, page, size));
    }

    @PostMapping("/{userId}/admin-credit")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ApiResponse<AdminCreditResponse>> adminCredit(
            Authentication auth,
            @PathVariable UUID userId,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody AdminCreditRequest request
    ) {
        UUID adminId = UUID.fromString(auth.getName());
        IdempotentResult<AdminCreditResponse> result =
                walletService.adminCredit(userId, request, adminId, idempotencyKey);
        return ResponseEntity.ok()
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(ApiResponse.ok("Cộng số dư demo thành công", result.value()));
    }
}
