package org.bank.bms.user.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.user.dto.CustomerStaffDetailsDto;
import org.bank.bms.user.dto.CustomerStaffSummaryDto;
import org.bank.bms.user.service.CustomerStaffService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/customers/staff")
public class CustomerStaffController {

    private final CustomerStaffService customerStaffService;

    public CustomerStaffController(CustomerStaffService customerStaffService) {
        this.customerStaffService = customerStaffService;
    }

    @GetMapping("/lookup")
    public Page<CustomerStaffSummaryDto> searchCustomers(
            @RequestParam String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request
    ) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(1, Math.min(size, 25)),
                Sort.by(Sort.Direction.ASC, "firstName").and(Sort.by("lastName")));
        return customerStaffService.searchCustomers(jwt.getSubject(), query, pageable, AuditUtils.getClientIpAddress(request));
    }

    @GetMapping("/{customerId}")
    public CustomerStaffDetailsDto getCustomerDetails(
            @PathVariable UUID customerId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest request
    ) {
        return customerStaffService.getCustomerDetails(
                customerId, jwt.getSubject(), AuditUtils.getClientIpAddress(request));
    }
}
