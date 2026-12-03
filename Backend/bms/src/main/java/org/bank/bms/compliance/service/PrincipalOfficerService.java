package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.PrincipalOfficerDecisionRequestDto;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.entity.PrincipalOfficerDecision;
import org.bank.bms.compliance.entity.PrincipalOfficerReview;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.bank.bms.compliance.repository.PrincipalOfficerReviewRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class PrincipalOfficerService {

    private final ComplianceAlertRepository complianceAlertRepository;
    private final PrincipalOfficerReviewRepository principalOfficerReviewRepository;
    private final AuditLogService auditLogService;

    public PrincipalOfficerService(
            ComplianceAlertRepository complianceAlertRepository,
            PrincipalOfficerReviewRepository principalOfficerReviewRepository,
            AuditLogService auditLogService
    ) {
        this.complianceAlertRepository = complianceAlertRepository;
        this.principalOfficerReviewRepository = principalOfficerReviewRepository;
        this.auditLogService = auditLogService;
    }

    // =========================================================
    // GET ESCALATED ALERTS
    // =========================================================

    @Transactional(readOnly = true)
    public Page<ComplianceAlert> getEscalatedAlerts(Pageable pageable) {

        return complianceAlertRepository
                .findByStatusOrderByCreatedAtDesc(
                        ComplianceAlertStatus.ESCALATED,
                        pageable
                );
    }


    // =========================================================
    // GET STR-REQUIRED CASES THAT STILL NEED A DRAFT
    // =========================================================

    @Transactional(readOnly = true)
    public Page<ComplianceAlert> getPendingStrDraftAlerts(
            User principalOfficer,
            Pageable pageable
    ) {
        return complianceAlertRepository.findPendingStrDraftAlerts(
                principalOfficer.getId(),
                PrincipalOfficerDecision.STR_REQUIRED,
                ComplianceAlertStatus.REPORTING,
                pageable
        );
    }

    // =========================================================
    // GET ESCALATED ALERT BY ID
    // =========================================================

    @Transactional(readOnly = true)
    public ComplianceAlert getEscalatedAlertById(UUID alertId) {

        ComplianceAlert alert = findAlert(alertId);

        if (alert.getStatus() != ComplianceAlertStatus.ESCALATED) {
            throw new IllegalStateException(
                    "This alert is not available for Principal Officer review"
            );
        }

        return alert;
    }

    // =========================================================
    // RECORD PRINCIPAL OFFICER DECISION
    // =========================================================

    @Transactional
    public PrincipalOfficerReview recordDecision(
            UUID alertId,
            PrincipalOfficerDecisionRequestDto request,
            User principalOfficer,
            String ipAddress
    ) {

        // Lock the alert to prevent concurrent decisions.
        ComplianceAlert alert = complianceAlertRepository
                .findByIdForUpdate(alertId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Compliance alert not found"
                ));

        if (alert.getStatus() != ComplianceAlertStatus.ESCALATED) {
            throw new IllegalStateException(
                    "Only escalated alerts can receive a Principal Officer decision"
            );
        }

        if (principalOfficerReviewRepository.existsByComplianceAlert_Id(alertId)) {
            throw new IllegalStateException(
                    "A Principal Officer decision has already been recorded for this alert"
            );
        }

        OffsetDateTime reviewedAt = OffsetDateTime.now();

        PrincipalOfficerReview review = new PrincipalOfficerReview();

        review.setComplianceAlert(alert);
        review.setPrincipalOfficer(principalOfficer);
        review.setDecision(request.decision());
        review.setDecisionNotes(request.decisionNotes().trim());
        review.setReviewedAt(reviewedAt);

        PrincipalOfficerReview savedReview =
                principalOfficerReviewRepository.save(review);

        if (request.decision() == PrincipalOfficerDecision.STR_REQUIRED) {

            alert.setStatus(ComplianceAlertStatus.REPORTING);

            logPrincipalOfficerAction(
                    principalOfficer,
                    "AML_STR_REQUIRED",
                    savedReview,
                    "Principal Officer decided that an STR is required",
                    ipAddress
            );

        } else {

            alert.setStatus(ComplianceAlertStatus.CLOSED);

            logPrincipalOfficerAction(
                    principalOfficer,
                    "AML_NO_STR_REQUIRED",
                    savedReview,
                    "Principal Officer decided that an STR is not required. The case was closed",
                    ipAddress
            );
        }

        complianceAlertRepository.save(alert);

        return savedReview;
    }

    // =========================================================
    // FIND ALERT
    // =========================================================

    private ComplianceAlert findAlert(UUID alertId) {

        return complianceAlertRepository
                .findById(alertId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Compliance alert not found"
                        )
                );
    }

    // =========================================================
    // AUDIT LOGGING
    // =========================================================

    private void logPrincipalOfficerAction(
            User principalOfficer,
            String action,
            PrincipalOfficerReview review,
            String description,
            String ipAddress
    ) {

        auditLogService.logAction(
                principalOfficer.getKeycloakSubject(),
                action,
                "PRINCIPAL_OFFICER_REVIEW",
                review.getId(),
                description,
                ipAddress
        );
    }
}
