package com.homesos247.user.address.service;

import com.homesos247.user.address.entity.ServiceZone;
import com.homesos247.user.address.entity.Ward;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.address.repository.WardRepository;
import com.homesos247.user.address.service.impl.GeoServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GeoServiceTest {

    @Mock
    private ServiceZoneRepository serviceZoneRepository;

    @Mock
    private WardRepository wardRepository;

    @InjectMocks
    private GeoServiceImpl geoService;

    @Test
    void searchWardsRoutesFourFilterCombinationsWithoutNullQueryParams() {
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Cụm Hà Đông - Thanh Liệt").build();
        Ward ward = Ward.builder().id(17).code("HN_HA_DONG").name("Phường Hà Đông")
                .oldDistrictLabel("Quận Hà Đông (cũ)").zone(zone).build();

        when(wardRepository.findAllWithZone()).thenReturn(List.of(ward));
        when(wardRepository.findAllByZoneIdWithZone(3)).thenReturn(List.of(ward));
        when(wardRepository.searchByKeyword("%hà đông%")).thenReturn(List.of(ward));
        when(wardRepository.searchByZoneIdAndKeyword(3, "%hà đông%")).thenReturn(List.of(ward));

        assertEquals(1, geoService.searchWards(null, null).size());
        assertEquals(1, geoService.searchWards(3, "  ").size());
        assertEquals(1, geoService.searchWards(null, " Hà Đông ").size());
        assertEquals(1, geoService.searchWards(3, "Hà Đông").size());

        verify(wardRepository).findAllWithZone();
        verify(wardRepository).findAllByZoneIdWithZone(3);
        verify(wardRepository).searchByKeyword("%hà đông%");
        verify(wardRepository).searchByZoneIdAndKeyword(3, "%hà đông%");
    }
}
