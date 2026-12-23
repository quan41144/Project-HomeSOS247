package com.homesos247.user.address.service;

import com.homesos247.user.address.dto.AddressDtos.AddressResponse;
import com.homesos247.user.address.dto.AddressDtos.UpsertAddressRequest;
import com.homesos247.user.address.entity.CustomerAddress;
import com.homesos247.user.address.entity.ServiceZone;
import com.homesos247.user.address.entity.Ward;
import com.homesos247.user.address.repository.CustomerAddressRepository;
import com.homesos247.user.address.repository.WardRepository;
import com.homesos247.user.address.service.impl.CustomerAddressServiceImpl;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerAddressServiceTest {

    @Mock
    private CustomerAddressRepository addressRepository;

    @Mock
    private WardRepository wardRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private CustomerAddressServiceImpl addressService;

    @Test
    void createFirstAddressForcesDefaultAndClearsExistingDefaults() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).build();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Cụm Hà Đông - Thanh Liệt").build();
        Ward ward = Ward.builder().id(17).code("HN_HA_DONG").name("Phường Hà Đông").oldDistrictLabel("Quận Hà Đông (cũ)").zone(zone).build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(wardRepository.findByIdWithZone(17)).thenReturn(Optional.of(ward));
        when(addressRepository.countByUserId(userId)).thenReturn(0L);
        when(addressRepository.save(any(CustomerAddress.class))).thenAnswer(inv -> {
            CustomerAddress a = inv.getArgument(0);
            a.setId(UUID.randomUUID());
            a.setCreatedAt(Instant.now());
            return a;
        });

        AddressResponse res = addressService.create(userId, new UpsertAddressRequest(
                17, "12 Quang Trung", "Nguyen A", "0912345678", false));

        assertTrue(res.isDefault());
        assertEquals("HN_HA_DONG", res.zoneCode());
        verify(addressRepository).clearDefaultByUserId(userId);
    }

    @Test
    void deleteDefaultPromotesLatestRemainingAddress() {
        UUID userId = UUID.randomUUID();
        UUID addrId = UUID.randomUUID();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Cụm Hà Đông").build();
        Ward ward = Ward.builder().id(17).code("HN_HA_DONG").name("Phường Hà Đông").zone(zone).build();
        CustomerAddress toDelete = CustomerAddress.builder()
                .id(addrId).user(User.builder().id(userId).build()).ward(ward).defaultAddress(true).build();
        CustomerAddress remaining = CustomerAddress.builder()
                .id(UUID.randomUUID()).user(User.builder().id(userId).build()).ward(ward).defaultAddress(false).build();

        when(addressRepository.findByIdAndUserIdWithWard(addrId, userId)).thenReturn(Optional.of(toDelete));
        when(addressRepository.findFirstByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Optional.of(remaining));

        addressService.delete(userId, addrId);

        assertTrue(remaining.isDefaultAddress());
        verify(addressRepository).delete(toDelete);
        verify(addressRepository).flush();
        verify(addressRepository).save(remaining);
    }
}
