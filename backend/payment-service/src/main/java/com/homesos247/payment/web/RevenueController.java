package com.homesos247.payment.web;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.payment.dto.PaymentDtos.DailyRevenueResponse;
import com.homesos247.payment.dto.PaymentDtos.RevenueSummaryResponse;
import com.homesos247.payment.service.RevenueService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/revenue")
public class RevenueController {

    private final RevenueService revenueService;

    public RevenueController(RevenueService revenueService) {
        this.revenueService = revenueService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<RevenueSummaryResponse> summary(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        return ApiResponse.ok("OK", revenueService.summary(from, to));
    }

    @GetMapping("/daily")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<List<DailyRevenueResponse>> daily(
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to
    ) {
        return ApiResponse.ok("OK", revenueService.daily(from, to));
    }
}
