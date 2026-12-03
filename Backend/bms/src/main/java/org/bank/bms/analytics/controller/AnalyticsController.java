package org.bank.bms.analytics.controller;

import org.bank.bms.analytics.dto.DashboardOverviewDto;
import org.bank.bms.analytics.service.AnalyticsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST Controller for accessing bank-wide Analytics and Reporting metrics.
 */
@RestController
@RequestMapping("/api/v1/analytics")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    // Retrieve top-level summary metrics for the Admin Dashboard
    @GetMapping("/dashboard")
    @PreAuthorize("hasRole('ADMIN')")
    public DashboardOverviewDto getDashboardOverview() {
        return analyticsService.getDashboardOverview();
    }
}