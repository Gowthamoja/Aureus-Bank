package org.bank.bms.compliance.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.compliance.dto.AmlCasePrincipalReviewResponseDto;
import org.bank.bms.compliance.dto.AmlInvestigationCaseResponseDto;
import org.bank.bms.compliance.dto.PrincipalOfficerDecisionRequestDto;
import org.bank.bms.compliance.entity.AmlInvestigationCase;
import org.bank.bms.compliance.service.AmlCasePrincipalOfficerService;
import org.bank.bms.compliance.service.AmlInvestigationCaseService;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.compliance.dto.StrReportRequestDto;
import org.bank.bms.compliance.dto.StrReportResponseDto;
import org.bank.bms.compliance.entity.StrReport;
import org.bank.bms.compliance.service.StrReportService;
import org.bank.bms.employee.repository.EmployeeRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/compliance/principal-officer/cases")
public class AmlCasePrincipalOfficerController {

    private final AmlCasePrincipalOfficerService principalOfficerService;
    private final AmlInvestigationCaseService caseService;
    private final UserRepository userRepository;
    private final StrReportService strReportService;
    private final EmployeeRepository employeeRepository;

    public AmlCasePrincipalOfficerController(
            AmlCasePrincipalOfficerService principalOfficerService,
            AmlInvestigationCaseService caseService,
            UserRepository userRepository,
            StrReportService strReportService,
            EmployeeRepository employeeRepository
    ) {
        this.principalOfficerService = principalOfficerService;
        this.caseService = caseService;
        this.userRepository = userRepository;
        this.strReportService = strReportService;
        this.employeeRepository = employeeRepository;
    }

    @GetMapping("/escalated")
    public Page<AmlInvestigationCaseResponseDto> getEscalatedCases(
            @PageableDefault(
                    size = 20,
                    sort = "updatedAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        return principalOfficerService.getEscalatedCases(pageable)
                .map(investigationCase ->
                        caseService.getCaseDetails(investigationCase.getId())
                );
    }

    @GetMapping("/decided")
    public Page<AmlInvestigationCaseResponseDto> getDecidedCases(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(
                    size = 20,
                    sort = "updatedAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        User principalOfficer = getCurrentUser(jwt);
        return principalOfficerService.getDecidedCases(principalOfficer, pageable)
                .map(investigationCase ->
                        caseService.getCaseDetails(investigationCase.getId())
                );
    }

    @GetMapping("/{caseId:[0-9a-fA-F-]+}")
    public AmlInvestigationCaseResponseDto getCase(
            @PathVariable UUID caseId
    ) {
        return caseService.getCaseDetails(caseId);
    }

    @PostMapping("/{caseId:[0-9a-fA-F-]+}/decision")
    public AmlCasePrincipalReviewResponseDto recordDecision(
            @PathVariable UUID caseId,
            @Valid @RequestBody PrincipalOfficerDecisionRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        User principalOfficer = getCurrentUser(jwt);

        return principalOfficerService.recordDecision(
                caseId,
                request,
                principalOfficer,
                AuditUtils.getClientIpAddress(httpRequest)
        );
    }

    private User getCurrentUser(Jwt jwt) {
        if (jwt == null) {
            throw new org.bank.bms.exception.AccessDeniedException(
                    "Authentication is required"
            );
        }

        return userRepository.findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User profile not found"
                        )
                );
    }

    @PostMapping("/{caseId:[0-9a-fA-F-]+}/str-reports")
    public StrReportResponseDto createCaseStrDraft(
            @PathVariable UUID caseId,
            @Valid @RequestBody StrReportRequestDto request,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        StrReport report = strReportService.createCaseDraft(
                caseId,
                request,
                getCurrentUser(jwt),
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return toStrReportResponseDto(report);
    }

    @PatchMapping("/str-reports/{reportId:[0-9a-fA-F-]+}/prepare")
    public StrReportResponseDto prepareCaseStr(
            @PathVariable UUID reportId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        StrReport report = strReportService.prepareReport(
                reportId,
                getCurrentUser(jwt),
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return toStrReportResponseDto(report);
    }

    @PatchMapping("/str-reports/{reportId:[0-9a-fA-F-]+}/submit")
    public StrReportResponseDto submitCaseStr(
            @PathVariable UUID reportId,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletRequest httpRequest
    ) {
        StrReport report = strReportService.submitReport(
                reportId,
                getCurrentUser(jwt),
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return toStrReportResponseDto(report);
    }

    private StrReportResponseDto toStrReportResponseDto(StrReport report) {
        UUID reviewId = report.getPrincipalOfficerReview() == null
                ? null
                : report.getPrincipalOfficerReview().getId();

        UUID alertId = report.getPrincipalOfficerReview() == null
                ? null
                : report.getPrincipalOfficerReview()
                .getComplianceAlert().getId();

        UUID caseId = report.getInvestigationCase() == null
                ? null
                : report.getInvestigationCase().getId();

        return new StrReportResponseDto(
                report.getId(),
                reviewId,
                alertId,
                caseId,
                report.getInvestigationCase() == null
                        ? null
                        : report.getInvestigationCase().getCaseReference(),
                report.getReportReference(),
                report.getReportDetails(),
                report.getStatus(),
                report.getPreparedBy() == null ? null : report.getPreparedBy().getId(),
                getPreparedByName(report),
                report.getPreparedBy() == null ? null : report.getPreparedBy().getEmail(),
                report.getPreparedAt(),
                report.getSubmittedAt(),
                report.getCreatedAt(),
                report.getUpdatedAt()
        );
    }


    private String getPreparedByName(StrReport report) {
        if (report.getPreparedBy() == null) {
            return null;
        }

        return employeeRepository.findByUserId(report.getPreparedBy().getId())
                .map(employee -> (nullToEmpty(employee.getFirstName()) + " "
                        + nullToEmpty(employee.getLastName())).trim())
                .filter(name -> !name.isBlank())
                .orElse(report.getPreparedBy().getEmail());
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
