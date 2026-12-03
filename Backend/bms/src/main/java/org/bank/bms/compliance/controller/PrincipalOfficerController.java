package org.bank.bms.compliance.controller;

import jakarta.validation.Valid;
import org.bank.bms.audit.util.AuditUtils;
import org.bank.bms.compliance.dto.ComplianceAlertResponseDto;
import org.bank.bms.compliance.dto.PrincipalOfficerDecisionRequestDto;
import org.bank.bms.compliance.dto.PrincipalOfficerReviewResponseDto;
import org.bank.bms.compliance.dto.StrReportRequestDto;
import org.bank.bms.compliance.dto.StrReportResponseDto;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.PrincipalOfficerReview;
import org.bank.bms.compliance.entity.StrReport;
import org.bank.bms.compliance.entity.StrReportStatus;
import org.bank.bms.compliance.service.PrincipalOfficerService;
import org.bank.bms.compliance.service.StrReportService;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;

import jakarta.servlet.http.HttpServletRequest;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/compliance/principal-officer")
public class PrincipalOfficerController {

    private final PrincipalOfficerService principalOfficerService;
    private final StrReportService strReportService;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;

    public PrincipalOfficerController(
            PrincipalOfficerService principalOfficerService,
            StrReportService strReportService,
            UserRepository userRepository,
            EmployeeRepository employeeRepository
    ) {
        this.principalOfficerService = principalOfficerService;
        this.strReportService = strReportService;
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
    }

    // =========================================================
    // GET ESCALATED ALERTS
    // =========================================================

    @GetMapping("/escalated")
    public Page<ComplianceAlertResponseDto> getEscalatedAlerts(
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {

        return principalOfficerService
                .getEscalatedAlerts(pageable)
                .map(this::toAlertResponseDto);
    }

    // =========================================================
    // GET STR-REQUIRED CASES THAT STILL NEED A DRAFT
    // =========================================================

    @GetMapping("/pending-str-drafts")
    public Page<ComplianceAlertResponseDto> getPendingStrDraftAlerts(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable
    ) {
        User principalOfficer = getCurrentUser(jwt);

        return principalOfficerService
                .getPendingStrDraftAlerts(principalOfficer, pageable)
                .map(this::toAlertResponseDto);
    }

    // =========================================================
    // GET ESCALATED ALERT BY ID
    // =========================================================

    @GetMapping("/{alertId:[0-9a-fA-F-]+}")
    public ComplianceAlertResponseDto getEscalatedAlertById(
            @PathVariable UUID alertId
    ) {

        ComplianceAlert alert =
                principalOfficerService.getEscalatedAlertById(alertId);

        return toAlertResponseDto(alert);
    }

    // =========================================================
    // RECORD PRINCIPAL OFFICER DECISION
    // =========================================================

    @PostMapping("/{alertId:[0-9a-fA-F-]+}/decision")
    public PrincipalOfficerReviewResponseDto recordDecision(
            @PathVariable UUID alertId,

            @Valid @RequestBody
            PrincipalOfficerDecisionRequestDto request,

            @AuthenticationPrincipal Jwt jwt,

            HttpServletRequest httpRequest
    ) {

        User principalOfficer = getCurrentUser(jwt);

        PrincipalOfficerReview review =
                principalOfficerService.recordDecision(
                        alertId,
                        request,
                        principalOfficer,
                        AuditUtils.getClientIpAddress(httpRequest)
                );

        return toReviewResponseDto(review);
    }

    // =========================================================
    // CREATE STR REPORT DRAFT
    // =========================================================

    @PostMapping("/{alertId:[0-9a-fA-F-]+}/str-reports")
    public StrReportResponseDto createStrReportDraft(
            @PathVariable UUID alertId,

            @Valid @RequestBody
            StrReportRequestDto request,

            @AuthenticationPrincipal Jwt jwt,

            HttpServletRequest httpRequest
    ) {

        User principalOfficer = getCurrentUser(jwt);

        StrReport report = strReportService.createDraft(
                alertId,
                request,
                principalOfficer,
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return toStrReportResponseDto(report);
    }

    // =========================================================
    // PREPARE STR REPORT
    // =========================================================

    @PatchMapping("/str-reports/{reportId:[0-9a-fA-F-]+}/prepare")
    public StrReportResponseDto prepareStrReport(
            @PathVariable UUID reportId,

            @AuthenticationPrincipal Jwt jwt,

            HttpServletRequest httpRequest
    ) {

        User principalOfficer = getCurrentUser(jwt);

        StrReport report = strReportService.prepareReport(
                reportId,
                principalOfficer,
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return toStrReportResponseDto(report);
    }

    // =========================================================
    // RECORD SIMULATED STR SUBMISSION
    // =========================================================

    @PatchMapping("/str-reports/{reportId:[0-9a-fA-F-]+}/submit")
    public StrReportResponseDto submitStrReport(
            @PathVariable UUID reportId,

            @AuthenticationPrincipal Jwt jwt,

            HttpServletRequest httpRequest
    ) {

        User principalOfficer = getCurrentUser(jwt);

        StrReport report = strReportService.submitReport(
                reportId,
                principalOfficer,
                AuditUtils.getClientIpAddress(httpRequest)
        );

        return toStrReportResponseDto(report);
    }

    // =========================================================
    // GET ALL STR REPORTS
    // =========================================================

    @GetMapping("/str-reports")
    public Page<StrReportResponseDto> getStrReports(
            @RequestParam(required = false) StrReportStatus status,

            @PageableDefault(
                    size = 20,
                    sort = "createdAt",
                    direction = Sort.Direction.DESC
            ) Pageable pageable,

            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {

        User currentUser = getCurrentUser(jwt);

        boolean isAdmin = authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN")
                );

        Page<StrReport> reports = status == null
                ? strReportService.getAllReports(pageable, currentUser, isAdmin)
                : strReportService.getReportsByStatus(
                status,
                pageable,
                currentUser,
                isAdmin
        );

        return reports.map(this::toStrReportResponseDto);
    }

    // =========================================================
    // GET STR REPORT BY ID
    // =========================================================

    @GetMapping("/str-reports/{reportId:[0-9a-fA-F-]+}")
    public StrReportResponseDto getStrReportById(
            @PathVariable UUID reportId,

            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication
    ) {

        User currentUser = getCurrentUser(jwt);

        boolean isAdmin = authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_ADMIN")
                );

        return toStrReportResponseDto(
                strReportService.getReportById(
                        reportId,
                        currentUser,
                        isAdmin
                )
        );
    }

    // =========================================================
    // GET CURRENT USER
    // =========================================================

    private User getCurrentUser(Jwt jwt) {

        return userRepository
                .findByKeycloakSubject(jwt.getSubject())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "User profile not found"
                        )
                );
    }

    // =========================================================
    // MAP COMPLIANCE ALERT RESPONSE
    // =========================================================

    private ComplianceAlertResponseDto toAlertResponseDto(
            ComplianceAlert alert
    ) {

        String customerName =
                (alert.getCustomer().getFirstName() == null
                        ? ""
                        : alert.getCustomer().getFirstName())
                        + " "
                        + (alert.getCustomer().getLastName() == null
                        ? ""
                        : alert.getCustomer().getLastName());

        return new ComplianceAlertResponseDto(
                alert.getId(),
                alert.getCustomer().getId(),
                customerName.trim(),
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

    // =========================================================
    // MAP PRINCIPAL OFFICER REVIEW RESPONSE
    // =========================================================

    private PrincipalOfficerReviewResponseDto toReviewResponseDto(
            PrincipalOfficerReview review
    ) {

        User officer = review.getPrincipalOfficer();

        String officerName = employeeRepository
                .findByUserId(officer.getId())
                .map(employee -> {

                    String firstName = employee.getFirstName() == null
                            ? ""
                            : employee.getFirstName().trim();

                    String lastName = employee.getLastName() == null
                            ? ""
                            : employee.getLastName().trim();

                    String fullName = (firstName + " " + lastName).trim();

                    return fullName.isEmpty()
                            ? officer.getEmail()
                            : fullName;
                })
                .orElse(officer.getEmail());

        return new PrincipalOfficerReviewResponseDto(
                review.getId(),
                review.getComplianceAlert().getId(),
                officer.getId(),
                officerName,
                review.getDecision(),
                review.getDecisionNotes(),
                review.getReviewedAt()
        );
    }

    // =========================================================
    // MAP STR REPORT RESPONSE
    // =========================================================

    private StrReportResponseDto toStrReportResponseDto(
            StrReport report
    ) {

        PrincipalOfficerReview legacyReview =
                report.getPrincipalOfficerReview();

        UUID reviewId = legacyReview == null
                ? null
                : legacyReview.getId();

        UUID alertId = legacyReview == null
                || legacyReview.getComplianceAlert() == null
                ? null
                : legacyReview.getComplianceAlert().getId();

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
                report.getPreparedBy() == null
                        ? null
                        : report.getPreparedBy().getId(),
                getPreparedByName(report),
                report.getPreparedBy() == null
                        ? null
                        : report.getPreparedBy().getEmail(),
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
