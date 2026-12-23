package com.homesos247.user.address.service.impl;

import com.homesos247.user.address.dto.AddressDtos.*;
import com.homesos247.user.address.entity.Ward;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.address.repository.WardRepository;
import com.homesos247.user.address.service.GeoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class GeoServiceImpl implements GeoService {

    private final ServiceZoneRepository serviceZoneRepository;
    private final WardRepository wardRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ServiceZoneResponse> listActiveZones() {
        return serviceZoneRepository.findByActiveTrueOrderByIdAsc().stream()
                .map(z -> new ServiceZoneResponse(z.getId(), z.getCode(), z.getName(), z.isActive()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<WardResponse> searchWards(Integer zoneId, String q) {
        String keyword = (q == null || q.isBlank()) ? null : q.trim().toLowerCase(Locale.ROOT);
        List<Ward> wards;
        if (keyword == null) {
            wards = (zoneId == null)
                    ? wardRepository.findAllWithZone()
                    : wardRepository.findAllByZoneIdWithZone(zoneId);
        } else {
            String pattern = "%" + keyword + "%";
            wards = (zoneId == null)
                    ? wardRepository.searchByKeyword(pattern)
                    : wardRepository.searchByZoneIdAndKeyword(zoneId, pattern);
        }
        return wards.stream()
                .map(w -> new WardResponse(
                        w.getId(), w.getCode(), w.getName(), w.getOldDistrictLabel(),
                        w.getZone().getId(), w.getZone().getCode(), w.getZone().getName()))
                .toList();
    }
}
