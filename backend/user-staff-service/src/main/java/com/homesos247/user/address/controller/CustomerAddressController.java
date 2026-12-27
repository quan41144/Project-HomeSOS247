package com.homesos247.user.address.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.address.dto.AddressDtos.*;
import com.homesos247.user.address.service.CustomerAddressService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class CustomerAddressController {

    private final CustomerAddressService addressService;

    @GetMapping("/api/v1/addresses")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<List<AddressResponse>> listMine(Authentication auth) {
        return ApiResponse.ok("OK", addressService.listMine(UUID.fromString(auth.getName())));
    }

    @PostMapping("/api/v1/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<AddressResponse> create(Authentication auth, @Valid @RequestBody UpsertAddressRequest req) {
        return ApiResponse.ok("Thêm địa chỉ thành công",
                addressService.create(UUID.fromString(auth.getName()), req));
    }

    @PutMapping("/api/v1/addresses/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<AddressResponse> update(
            Authentication auth, @PathVariable UUID id, @Valid @RequestBody UpsertAddressRequest req) {
        return ApiResponse.ok("Cập nhật địa chỉ thành công",
                addressService.update(UUID.fromString(auth.getName()), id, req));
    }

    @DeleteMapping("/api/v1/addresses/{id}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<Void> delete(Authentication auth, @PathVariable UUID id) {
        addressService.delete(UUID.fromString(auth.getName()), id);
        return ApiResponse.ok("Xóa địa chỉ thành công", null);
    }

    /** Endpoint nội bộ cho commerce-service lấy address_snapshot khi tạo đơn */
    @GetMapping("/internal/users/{userId}/addresses/{addressId}")
    public ApiResponse<AddressResponse> getInternal(@PathVariable UUID userId, @PathVariable UUID addressId) {
        return ApiResponse.ok("OK", addressService.getById(userId, addressId));
    }
}
