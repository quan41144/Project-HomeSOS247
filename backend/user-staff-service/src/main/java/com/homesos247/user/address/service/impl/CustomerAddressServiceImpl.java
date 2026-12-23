package com.homesos247.user.address.service.impl;

import com.homesos247.user.address.dto.AddressDtos.*;
import com.homesos247.user.address.entity.CustomerAddress;
import com.homesos247.user.address.entity.Ward;
import com.homesos247.user.address.repository.CustomerAddressRepository;
import com.homesos247.user.address.repository.WardRepository;
import com.homesos247.user.address.service.CustomerAddressService;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CustomerAddressServiceImpl implements CustomerAddressService {

    private final CustomerAddressRepository addressRepository;
    private final WardRepository wardRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public List<AddressResponse> listMine(UUID userId) {
        return addressRepository.findAllByUserIdWithWard(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public AddressResponse getById(UUID userId, UUID addressId) {
        CustomerAddress addr = addressRepository.findByIdAndUserIdWithWard(addressId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ"));
        return toResponse(addr);
    }

    @Override
    @Transactional
    public AddressResponse create(UUID userId, UpsertAddressRequest req) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        Ward ward = wardRepository.findByIdWithZone(req.wardId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phường/Xã không tồn tại"));

        boolean makeDefault = req.isDefault() || addressRepository.countByUserId(userId) == 0;
        if (makeDefault) {
            // Bắt buộc flush bỏ mặc định cũ trước khi insert để không đụng uq_customer_addresses_default
            addressRepository.clearDefaultByUserId(userId);
        }

        CustomerAddress saved = addressRepository.save(CustomerAddress.builder()
                .user(user)
                .ward(ward)
                .streetDetail(req.streetDetail().trim())
                .recipientName(req.recipientName().trim())
                .recipientPhone(req.recipientPhone().trim())
                .defaultAddress(makeDefault)
                .build());
        saved.setWard(ward);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public AddressResponse update(UUID userId, UUID addressId, UpsertAddressRequest req) {
        CustomerAddress addr = addressRepository.findByIdAndUserIdWithWard(addressId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ"));
        Ward ward = wardRepository.findByIdWithZone(req.wardId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Phường/Xã không tồn tại"));

        if (req.isDefault() && !addr.isDefaultAddress()) {
            addressRepository.clearDefaultByUserId(userId);
            // Reload sau clearAutomatically để tránh detached entity
            addr = addressRepository.findByIdAndUserIdWithWard(addressId, userId).orElseThrow();
            addr.setDefaultAddress(true);
        } else if (!req.isDefault() && addr.isDefaultAddress() && addressRepository.countByUserId(userId) > 1) {
            addr.setDefaultAddress(false);
        }

        addr.setWard(ward);
        addr.setStreetDetail(req.streetDetail().trim());
        addr.setRecipientName(req.recipientName().trim());
        addr.setRecipientPhone(req.recipientPhone().trim());

        CustomerAddress saved = addressRepository.save(addr);
        saved.setWard(ward);
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID userId, UUID addressId) {
        CustomerAddress addr = addressRepository.findByIdAndUserIdWithWard(addressId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy địa chỉ"));
        boolean wasDefault = addr.isDefaultAddress();
        addressRepository.delete(addr);
        addressRepository.flush();

        if (wasDefault) {
            addressRepository.findFirstByUserIdOrderByCreatedAtDesc(userId).ifPresent(next -> {
                next.setDefaultAddress(true);
                addressRepository.save(next);
            });
        }
    }

    private AddressResponse toResponse(CustomerAddress a) {
        Ward w = a.getWard();
        return new AddressResponse(
                a.getId(), w.getId(), w.getName(), w.getOldDistrictLabel(),
                w.getZone().getId(), w.getZone().getCode(), w.getZone().getName(),
                a.getStreetDetail(), a.getRecipientName(), a.getRecipientPhone(),
                a.isDefaultAddress(), a.getCreatedAt()
        );
    }
}
