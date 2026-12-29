package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.payment.dto.PaymentDtos.GenerateVietQrRequest;
import com.homesos247.payment.dto.PaymentDtos.VietQrResponse;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import com.homesos247.payment.service.VietQrService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/vietqr")
public class VietQrController {

    private final VietQrService vietQrService;

    public VietQrController(VietQrService vietQrService) {
        this.vietQrService = vietQrService;
    }

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ResponseEntity<ApiResponse<VietQrResponse>> generate(
            Authentication auth,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody GenerateVietQrRequest request
    ) {
        IdempotentResult<VietQrResponse> result =
                vietQrService.generate(UUID.fromString(auth.getName()), request, idempotencyKey);
        return ResponseEntity.ok()
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(ApiResponse.ok("Tạo mã VietQR thành công", result.value()));
    }

    @GetMapping("/my")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ApiResponse<List<VietQrResponse>> myCodes(Authentication auth) {
        return ApiResponse.ok("OK", vietQrService.listMyCodes(UUID.fromString(auth.getName())));
    }

    @GetMapping("/{paymentCode}")
    @PreAuthorize("hasAnyRole('CUSTOMER', 'ADMIN')")
    public ApiResponse<VietQrResponse> getByCode(
            Authentication auth,
            @PathVariable String paymentCode
    ) {
        String role = auth.getAuthorities().stream()
                .map(a -> a.getAuthority().replaceFirst("^ROLE_", ""))
                .filter("ADMIN"::equals)
                .findFirst()
                .orElse("CUSTOMER");
        return ApiResponse.ok("OK", vietQrService.getByPaymentCode(paymentCode, UUID.fromString(auth.getName()), role));
    }
}
