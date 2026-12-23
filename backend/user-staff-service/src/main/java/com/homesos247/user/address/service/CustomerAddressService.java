package com.homesos247.user.address.service;

import com.homesos247.user.address.dto.AddressDtos.*;

import java.util.List;
import java.util.UUID;

public interface CustomerAddressService {
    List<AddressResponse> listMine(UUID userId);
    AddressResponse getById(UUID userId, UUID addressId);
    AddressResponse create(UUID userId, UpsertAddressRequest req);
    AddressResponse update(UUID userId, UUID addressId, UpsertAddressRequest req);
    void delete(UUID userId, UUID addressId);
}
