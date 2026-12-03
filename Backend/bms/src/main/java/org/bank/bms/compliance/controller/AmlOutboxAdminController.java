package org.bank.bms.compliance.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.compliance.dto.AmlOutboxEventResponseDto;
import org.bank.bms.compliance.dto.AmlOutboxSummaryResponseDto;
import org.bank.bms.compliance.service.AmlOutboxAdminService;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/compliance/aml-outbox")
@PreAuthorize("hasRole('ADMIN')")
public class AmlOutboxAdminController {

    private final AmlOutboxAdminService amlOutboxAdminService;
    private final UserRepository userRepository;

    public AmlOutboxAdminController(
            AmlOutboxAdminService amlOutboxAdminService,
            UserRepository userRepository
    ) {
        this.amlOutboxAdminService = amlOutboxAdminService;
        this.userRepository = userRepository;
    }

    @GetMapping("/summary")
    public AmlOutboxSummaryResponseDto getSummary() {
        return amlOutboxAdminService.getSummary();
    }

    @GetMapping("/failed")
    public Page<AmlOutboxEventResponseDto> getFailedEvents(
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {

        if (pageable.getPageSize() > 100) {
            throw new IllegalArgumentException(
                    "Page size cannot exceed 100"
            );
        }

        return amlOutboxAdminService.getFailedEvents(pageable);
    }

    @PostMapping("/{eventId}/retry")
    public AmlOutboxEventResponseDto retryFailedEvent(
            @PathVariable UUID eventId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {

        User admin = userRepository
                .findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Administrator user profile not found"
                ));

        return amlOutboxAdminService.retryFailedEvent(
                eventId,
                admin,
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }
}
