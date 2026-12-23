package com.homesos247.user.address.service;

import com.homesos247.user.address.dto.AddressDtos.*;

import java.util.List;

public interface GeoService {
    List<ServiceZoneResponse> listActiveZones();
    List<WardResponse> searchWards(Integer zoneId, String q);
}
