package com.homesos247.user.address.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.address.dto.AddressDtos.*;
import com.homesos247.user.address.service.GeoService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class GeoController {

    private final GeoService geoService;

    @GetMapping("/service-zones")
    public ApiResponse<List<ServiceZoneResponse>> listZones() {
        return ApiResponse.ok("OK", geoService.listActiveZones());
    }

    @GetMapping("/wards")
    public ApiResponse<List<WardResponse>> searchWards(
            @RequestParam(required = false) Integer zoneId,
            @RequestParam(required = false) String q) {
        return ApiResponse.ok("OK", geoService.searchWards(zoneId, q));
    }
}
