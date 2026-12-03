package org.bank.bms.compliance.controller;

import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.compliance.dto.ComplianceAlertActionRequestDto;
import org.bank.bms.compliance.dto.ComplianceAlertResponseDto;
import org.bank.bms.compliance.dto.ComplianceInvestigationRequestDto;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.service.ComplianceAlertService;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.bank.bms.exception.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/compliance/alerts")
public class ComplianceAlertController {

    private final ComplianceAlertService complianceAlertService;
    private final UserRepository userRepository;

    public ComplianceAlertController(
            ComplianceAlertService complianceAlertService,
            UserRepository userRepository
    ) {
        this.complianceAlertService = complianceAlertService;
        this.userRepository = userRepository;
    }

    // =========================================================
    // GET ALL COMPLIANCE ALERTS
    // =========================================================

    @GetMapping
    public Page<ComplianceAlertResponseDto> getAllAlerts(
            @RequestParam(required = false) ComplianceAlertStatus status,
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {

        Page<ComplianceAlert> alerts = status == null
                ? complianceAlertService.getAllAlerts(pageable)
                : complianceAlertService.getAlertsByStatus(status, pageable);

        return alerts.map(this::toResponseDto);
    }

    // =========================================================
    // GET ALERT BY ID
    // =========================================================

    @GetMapping("/{alertId}")
    public ComplianceAlertResponseDto getAlertById(
            @PathVariable UUID alertId
    ) {

        ComplianceAlert alert =
                complianceAlertService.getAlertById(alertId);

        return toResponseDto(alert);
    }

    // =========================================================
    // START INVESTIGATION
    // =========================================================

    @PostMapping("/{alertId}/investigate")
    public ComplianceAlertResponseDto investigateAlert(
            @PathVariable UUID alertId,
            @Valid @RequestBody ComplianceInvestigationRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {

        User reviewer = getCurrentUser(jwt);
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        ComplianceAlert alert =
                complianceAlertService.investigateAlert(
                        alertId,
                        request,
                        reviewer,
                        ipAddress
                );

        return toResponseDto(alert);
    }

    // =========================================================
    // ESCALATE ALERT
    // =========================================================

    @PostMapping("/{alertId}/escalate")
    public ComplianceAlertResponseDto escalateAlert(
            @PathVariable UUID alertId,
            @Valid @RequestBody(required = false)
            ComplianceAlertActionRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {

        User reviewer = getCurrentUser(jwt);
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        ComplianceAlert alert =
                complianceAlertService.escalateAlert(
                        alertId,
                        request,
                        reviewer,
                        ipAddress
                );

        return toResponseDto(alert);
    }

    // =========================================================
    // CLOSE ALERT
    // =========================================================

    @PostMapping("/{alertId}/close")
    public ComplianceAlertResponseDto closeAlert(
            @PathVariable UUID alertId,
            @Valid @RequestBody(required = false)
            ComplianceAlertActionRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {

        User reviewer = getCurrentUser(jwt);
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        ComplianceAlert alert =
                complianceAlertService.closeAlert(
                        alertId,
                        request,
                        reviewer,
                        ipAddress
                );

        return toResponseDto(alert);
    }

    // =========================================================
    // DISMISS ALERT
    // =========================================================

    @PostMapping("/{alertId}/dismiss")
    public ComplianceAlertResponseDto dismissAlert(
            @PathVariable UUID alertId,
            @Valid @RequestBody(required = false)
            ComplianceAlertActionRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {

        User reviewer = getCurrentUser(jwt);
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        ComplianceAlert alert =
                complianceAlertService.dismissAlert(
                        alertId,
                        request,
                        reviewer,
                        ipAddress
                );

        return toResponseDto(alert);
    }

    // =========================================================
    // GET CURRENT LOGGED-IN USER
    // =========================================================

    private User getCurrentUser(Jwt jwt) {

        if (jwt == null) {
            throw new AccessDeniedException(
                    "Authentication is required"
            );
        }

        return userRepository
                .findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() ->
                        new AccessDeniedException(
                                "User profile not found"
                        )
                );
    }

    // =========================================================
    // CONVERT ENTITY TO RESPONSE DTO
    // =========================================================

    private ComplianceAlertResponseDto toResponseDto(
            ComplianceAlert alert
    ) {

        String firstName = alert.getCustomer().getFirstName() == null
                ? ""
                : alert.getCustomer().getFirstName().trim();

        String lastName = alert.getCustomer().getLastName() == null
                ? ""
                : alert.getCustomer().getLastName().trim();

        String customerName = (firstName + " " + lastName).trim();

        return new ComplianceAlertResponseDto(
                alert.getId(),
                alert.getCustomer().getId(),
                customerName,
                alert.getTriggeringTransaction().getId(),
                alert.getAlertType(),
                alert.getDescription(),
                alert.getStatus(),
                alert.getInvestigationNotes(),
                alert.getReviewedBy() != null
                        ? alert.getReviewedBy().getId()
                        : null,
                alert.getReviewedAt(),
                alert.getCreatedAt(),
                alert.getUpdatedAt()
        );
    }
}
