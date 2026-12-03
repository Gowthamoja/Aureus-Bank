package org.bank.bms.compliance.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.compliance.dto.AmlCaseAssignmentRequestDto;
import org.bank.bms.compliance.dto.AmlCaseEscalationRequestDto;
import org.bank.bms.compliance.dto.AmlCaseNoteRequestDto;
import org.bank.bms.compliance.dto.AmlInvestigationCaseResponseDto;
import org.bank.bms.compliance.dto.AmlInvestigationCaseSummaryDto;
import org.bank.bms.compliance.entity.AmlCaseStatus;
import org.bank.bms.compliance.service.AmlInvestigationCaseService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/compliance/cases")
public class AmlInvestigationCaseController {

    private final AmlInvestigationCaseService caseService;
    private final UserRepository userRepository;

    public AmlInvestigationCaseController(
            AmlInvestigationCaseService caseService,
            UserRepository userRepository
    ) {
        this.caseService = caseService;
        this.userRepository = userRepository;
    }

    @GetMapping
    public Page<AmlInvestigationCaseSummaryDto> getCases(
            @RequestParam(required = false) AmlCaseStatus status,
            @RequestParam(required = false) String search,
            @PageableDefault(
                    size = 20,
                    sort = "updatedAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        return caseService.getCases(status, search, pageable);
    }

    @GetMapping("/submitted-by-me")
    public Page<AmlInvestigationCaseSummaryDto> getCasesSubmittedByCurrentOfficer(
            @RequestParam(required = false) AmlCaseStatus status,
            @RequestParam(required = false) String search,
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(
                    size = 20,
                    sort = "updatedAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        return caseService.getCasesEscalatedBy(
                getCurrentUser(jwt),
                status,
                search,
                pageable
        );
    }

    @GetMapping("/{caseId:[0-9a-fA-F-]+}")
    public AmlInvestigationCaseResponseDto getCase(
            @PathVariable UUID caseId
    ) {
        return caseService.getCaseDetails(caseId);
    }

    @PostMapping("/{caseId:[0-9a-fA-F-]+}/assignment")
    public AmlInvestigationCaseResponseDto assignCase(
            @PathVariable UUID caseId,
            @Valid @RequestBody AmlCaseAssignmentRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        User actor = getCurrentUser(jwt);

        return caseService.assignCase(
                caseId,
                request,
                actor,
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    @PostMapping("/{caseId:[0-9a-fA-F-]+}/escalate")
    public AmlInvestigationCaseResponseDto escalateCase(
            @PathVariable UUID caseId,
            @Valid @RequestBody AmlCaseEscalationRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        User actor = getCurrentUser(jwt);

        return caseService.escalateCase(
                caseId,
                request,
                actor,
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    @PostMapping("/{caseId:[0-9a-fA-F-]+}/notes")
    public AmlInvestigationCaseResponseDto addNote(
            @PathVariable UUID caseId,
            @Valid @RequestBody AmlCaseNoteRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        User actor = getCurrentUser(jwt);

        return caseService.addNote(
                caseId,
                request,
                actor,
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    private User getCurrentUser(Jwt jwt) {
        if (jwt == null) {
            throw new AccessDeniedException(
                    "Authentication is required"
            );
        }

        return userRepository.findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() -> new AccessDeniedException(
                        "User profile not found"
                ));
    }
}
