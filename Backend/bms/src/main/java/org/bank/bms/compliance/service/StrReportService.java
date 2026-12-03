package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.StrReportRequestDto;
import org.bank.bms.compliance.entity.*;
import org.bank.bms.compliance.repository.*;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;

@Service
public class StrReportService {

    private final StrReportRepository strReportRepository;
    private final PrincipalOfficerReviewRepository principalOfficerReviewRepository;
    private final AmlCasePrincipalReviewRepository caseReviewRepository;
    private final AmlInvestigationCaseRepository caseRepository;
    private final ComplianceAlertRepository complianceAlertRepository;
    private final AmlCaseActivityRepository activityRepository;
    private final AuditLogService auditLogService;

    public StrReportService(
            StrReportRepository strReportRepository,
            PrincipalOfficerReviewRepository principalOfficerReviewRepository,
            AmlCasePrincipalReviewRepository caseReviewRepository,
            AmlInvestigationCaseRepository caseRepository,
            ComplianceAlertRepository complianceAlertRepository,
            AmlCaseActivityRepository activityRepository,
            AuditLogService auditLogService
    ) {
        this.strReportRepository = strReportRepository;
        this.principalOfficerReviewRepository = principalOfficerReviewRepository;
        this.caseReviewRepository = caseReviewRepository;
        this.caseRepository = caseRepository;
        this.complianceAlertRepository = complianceAlertRepository;
        this.activityRepository = activityRepository;
        this.auditLogService = auditLogService;
    }

    // Legacy alert-level draft creation.

    @Transactional
    public StrReport createDraft(
            UUID alertId,
            StrReportRequestDto request,
            User principalOfficer,
            String ipAddress
    ) {
        PrincipalOfficerReview review =
                principalOfficerReviewRepository
                        .findByComplianceAlert_IdForUpdate(alertId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Principal Officer review not found for this alert"
                                )
                        );

        if (!review.getPrincipalOfficer().getId()
                .equals(principalOfficer.getId())) {
            throw new IllegalStateException(
                    "You are not authorized to manage this STR report"
            );
        }

        if (review.getDecision() != PrincipalOfficerDecision.STR_REQUIRED
                || review.getComplianceAlert().getStatus()
                != ComplianceAlertStatus.REPORTING) {
            throw new IllegalStateException(
                    "This alert is not available for STR report preparation"
            );
        }

        if (strReportRepository.existsByPrincipalOfficerReview_Id(
                review.getId())) {
            throw new IllegalStateException(
                    "An STR report already exists for this review"
            );
        }

        StrReport report = new StrReport();
        report.setPrincipalOfficerReview(review);
        report.setReportReference(generateReportReference());
        report.setReportDetails(request.reportDetails().trim());
        report.setStatus(StrReportStatus.DRAFT);
        report.setPreparedBy(principalOfficer);

        StrReport saved = strReportRepository.save(report);

        logAction(
                principalOfficer,
                "STR_REPORT_DRAFT_CREATED",
                saved,
                "Created a draft STR report for an alert",
                ipAddress
        );

        return saved;
    }

    // New case-level draft creation.

    @Transactional
    public StrReport createCaseDraft(
            UUID caseId,
            StrReportRequestDto request,
            User principalOfficer,
            String ipAddress
    ) {
        validatePrincipalOfficer(principalOfficer);

        AmlInvestigationCase investigationCase =
                caseRepository.findByIdForUpdate(caseId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "AML investigation case not found"
                                )
                        );

        AmlCasePrincipalReview review =
                caseReviewRepository.findByInvestigationCase_Id(caseId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Principal Officer decision not found for this case"
                                )
                        );

        if (!review.getPrincipalOfficer().getId()
                .equals(principalOfficer.getId())) {
            throw new IllegalStateException(
                    "Only the Principal Officer who decided this case can prepare its STR report"
            );
        }

        if (review.getDecision() != PrincipalOfficerDecision.STR_REQUIRED
                || investigationCase.getStatus() != AmlCaseStatus.REPORTING) {
            throw new IllegalStateException(
                    "This case is not approved for STR reporting"
            );
        }

        if (strReportRepository.existsByInvestigationCase_Id(caseId)) {
            throw new IllegalStateException(
                    "An STR report already exists for this case"
            );
        }

        StrReport report = new StrReport();
        report.setInvestigationCase(investigationCase);
        report.setReportReference(generateReportReference());
        report.setReportDetails(request.reportDetails().trim());
        report.setStatus(StrReportStatus.DRAFT);
        report.setPreparedBy(principalOfficer);

        StrReport saved = strReportRepository.save(report);

        recordCaseActivity(
                investigationCase,
                principalOfficer,
                AmlCaseActivityType.REPORT_UPDATED,
                "STR report draft created: " + saved.getReportReference()
        );

        logAction(
                principalOfficer,
                "AML_CASE_STR_DRAFT_CREATED",
                saved,
                "Created case-level STR report draft",
                ipAddress
        );

        return saved;
    }

    @Transactional
    public StrReport prepareReport(
            UUID reportId,
            User principalOfficer,
            String ipAddress
    ) {
        StrReport report = findOwnedReportForUpdate(
                reportId,
                principalOfficer
        );

        if (report.getStatus() != StrReportStatus.DRAFT) {
            throw new IllegalStateException(
                    "Only draft STR reports can be prepared"
            );
        }

        report.setStatus(StrReportStatus.PREPARED);
        report.setPreparedAt(OffsetDateTime.now());

        StrReport saved = strReportRepository.save(report);

        if (saved.getInvestigationCase() != null) {
            recordCaseActivity(
                    saved.getInvestigationCase(),
                    principalOfficer,
                    AmlCaseActivityType.REPORT_UPDATED,
                    "STR report prepared: " + saved.getReportReference()
            );
        }

        logAction(
                principalOfficer,
                "STR_REPORT_PREPARED",
                saved,
                "Prepared STR report for simulated submission",
                ipAddress
        );

        return saved;
    }

    @Transactional
    public StrReport submitReport(
            UUID reportId,
            User principalOfficer,
            String ipAddress
    ) {
        StrReport report = findOwnedReportForUpdate(
                reportId,
                principalOfficer
        );

        if (report.getStatus() != StrReportStatus.PREPARED) {
            throw new IllegalStateException(
                    "Only prepared STR reports can be submitted"
            );
        }

        OffsetDateTime submittedAt = OffsetDateTime.now();

        if (report.getInvestigationCase() != null) {
            AmlInvestigationCase investigationCase =
                    caseRepository.findByIdForUpdate(
                            report.getInvestigationCase().getId()
                    ).orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Associated investigation case not found"
                            )
                    );

            if (investigationCase.getStatus() != AmlCaseStatus.REPORTING) {
                throw new IllegalStateException(
                        "The associated case is not in reporting status"
                );
            }

            investigationCase.setStatus(AmlCaseStatus.STR_SUBMITTED);
            investigationCase.setClosedAt(submittedAt);
            caseRepository.save(investigationCase);

            for (ComplianceAlert alert : investigationCase.getAlerts()) {
                if (alert.getStatus() == ComplianceAlertStatus.REPORTING) {
                    alert.setStatus(ComplianceAlertStatus.STR_SUBMITTED);
                }
            }

            recordCaseActivity(
                    investigationCase,
                    principalOfficer,
                    AmlCaseActivityType.REPORT_UPDATED,
                    "STR report submitted: " + report.getReportReference()
                            + ". This records simulated submission only."
            );

        } else {
            UUID alertId = report.getPrincipalOfficerReview()
                    .getComplianceAlert().getId();

            ComplianceAlert alert = complianceAlertRepository
                    .findByIdForUpdate(alertId)
                    .orElseThrow(() ->
                            new ResourceNotFoundException(
                                    "Associated compliance alert not found"
                            )
                    );

            if (alert.getStatus() != ComplianceAlertStatus.REPORTING) {
                throw new IllegalStateException(
                        "The associated compliance alert is not in reporting status"
                );
            }

            alert.setStatus(ComplianceAlertStatus.STR_SUBMITTED);
            complianceAlertRepository.save(alert);
        }

        report.setStatus(StrReportStatus.SUBMITTED);
        report.setSubmittedAt(submittedAt);

        StrReport saved = strReportRepository.save(report);

        logAction(
                principalOfficer,
                "STR_REPORT_SUBMITTED",
                saved,
                "Recorded simulated STR report submission. No actual FIU-IND submission was performed.",
                ipAddress
        );

        return saved;
    }

    @Transactional(readOnly = true)
    public StrReport getReportById(
            UUID reportId,
            User currentUser,
            boolean isAdmin
    ) {
        StrReport report = strReportRepository.findDetailedById(reportId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("STR report not found")
                );

        if (!isAdmin) {
            validateReportOwnership(report, currentUser);
        }

        return report;
    }

    @Transactional(readOnly = true)
    public Page<StrReport> getAllReports(
            Pageable pageable,
            User currentUser,
            boolean isAdmin
    ) {
        return isAdmin
                ? strReportRepository.findAllByOrderByCreatedAtDesc(pageable)
                : strReportRepository.findReportsForPrincipalOfficer(
                currentUser.getId(),
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<StrReport> getReportsByStatus(
            StrReportStatus status,
            Pageable pageable,
            User currentUser,
            boolean isAdmin
    ) {
        return isAdmin
                ? strReportRepository.findByStatusOrderByCreatedAtDesc(
                status,
                pageable
        )
                : strReportRepository.findReportsForPrincipalOfficerByStatus(
                currentUser.getId(),
                status,
                pageable
        );
    }

    private StrReport findOwnedReportForUpdate(
            UUID reportId,
            User principalOfficer
    ) {
        StrReport report = strReportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("STR report not found")
                );

        validateReportOwnership(report, principalOfficer);
        return report;
    }

    private void validateReportOwnership(
            StrReport report,
            User principalOfficer
    ) {
        boolean ownedByOfficer = false;

        if (report.getPrincipalOfficerReview() != null) {
            ownedByOfficer = report.getPrincipalOfficerReview()
                    .getPrincipalOfficer().getId()
                    .equals(principalOfficer.getId());
        }

        if (report.getInvestigationCase() != null
                && report.getInvestigationCase().getPrincipalOfficerReview() != null) {
            ownedByOfficer = report.getInvestigationCase()
                    .getPrincipalOfficerReview()
                    .getPrincipalOfficer().getId()
                    .equals(principalOfficer.getId());
        }

        if (!ownedByOfficer) {
            throw new ResourceNotFoundException("STR report not found");
        }
    }

    private void validatePrincipalOfficer(User user) {
        if (user == null
                || !"ACTIVE".equalsIgnoreCase(user.getStatus())
                || !"PRINCIPAL_OFFICER".equalsIgnoreCase(user.getRole())) {
            throw new org.bank.bms.exception.AccessDeniedException(
                    "Only an active Principal Officer can manage STR reports"
            );
        }
    }

    private void recordCaseActivity(
            AmlInvestigationCase investigationCase,
            User actor,
            AmlCaseActivityType type,
            String message
    ) {
        AmlCaseActivity activity = new AmlCaseActivity();
        activity.setInvestigationCase(investigationCase);
        activity.setActor(actor);
        activity.setActivityType(type);
        activity.setMessage(message);
        activityRepository.save(activity);
    }

    private String generateReportReference() {
        String date = OffsetDateTime.now().format(
                DateTimeFormatter.ofPattern("yyyyMMdd")
        );

        String uniquePart = UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase(Locale.ROOT);

        return "STR-" + date + "-" + uniquePart;
    }

    private void logAction(
            User principalOfficer,
            String action,
            StrReport report,
            String description,
            String ipAddress
    ) {
        auditLogService.logAction(
                principalOfficer.getKeycloakSubject(),
                action,
                "STR_REPORT",
                report.getId(),
                description,
                ipAddress
        );
    }
}
