
package org.bank.bms.compliance.controller;

import org.bank.bms.compliance.dto.ComplianceDashboardResponseDto;
import org.bank.bms.compliance.service.ComplianceDashboardService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/compliance/alerts")
public class ComplianceDashboardController {

    private final ComplianceDashboardService complianceDashboardService;

    public ComplianceDashboardController(
            ComplianceDashboardService complianceDashboardService
    ) {
        this.complianceDashboardService = complianceDashboardService;
    }

    // =========================================================
    // GET COMPLIANCE DASHBOARD SUMMARY
    // =========================================================

    @GetMapping("/dashboard")
    public ComplianceDashboardResponseDto getDashboardSummary() {

        return complianceDashboardService.getDashboardSummary();
    }
}
