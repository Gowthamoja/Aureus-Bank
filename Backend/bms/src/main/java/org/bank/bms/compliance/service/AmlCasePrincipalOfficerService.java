package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.AmlCasePrincipalReviewResponseDto;
import org.bank.bms.compliance.dto.PrincipalOfficerDecisionRequestDto;
import org.bank.bms.compliance.entity.*;
import org.bank.bms.compliance.repository.*;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class AmlCasePrincipalOfficerService {

    private final AmlInvestigationCaseRepository caseRepository;
    private final AmlCasePrincipalReviewRepository reviewRepository;
    private final AmlCaseActivityRepository activityRepository;
    private final AuditLogService auditLogService;

    public AmlCasePrincipalOfficerService(
            AmlInvestigationCaseRepository caseRepository,
            AmlCasePrincipalReviewRepository reviewRepository,
            AmlCaseActivityRepository activityRepository,
            AuditLogService auditLogService
    ) {
        this.caseRepository = caseRepository;
        this.reviewRepository = reviewRepository;
        this.activityRepository = activityRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<AmlInvestigationCase> getEscalatedCases(Pageable pageable) {
        return caseRepository.findByStatusOrderByUpdatedAtDesc(
                AmlCaseStatus.ESCALATED,
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<AmlInvestigationCase> getDecidedCases(
            User principalOfficer,
            Pageable pageable
    ) {
        validatePrincipalOfficer(principalOfficer);
        return caseRepository
                .findByPrincipalOfficerReview_PrincipalOfficer_IdOrderByUpdatedAtDesc(
                        principalOfficer.getId(),
                        pageable
                );
    }

    @Transactional
    public AmlCasePrincipalReviewResponseDto recordDecision(
            UUID caseId,
            PrincipalOfficerDecisionRequestDto request,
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

        if (investigationCase.getStatus() != AmlCaseStatus.ESCALATED) {
            throw new IllegalStateException(
                    "Only escalated cases can receive a Principal Officer decision"
            );
        }

        if (reviewRepository.existsByInvestigationCase_Id(caseId)) {
            throw new IllegalStateException(
                    "A final Principal Officer decision already exists for this case"
            );
        }

        String decisionNotes = request.decisionNotes().trim();

        if (decisionNotes.isEmpty()) {
            throw new IllegalArgumentException(
                    "Decision notes cannot be empty"
            );
        }

        AmlCasePrincipalReview review = new AmlCasePrincipalReview();
        review.setInvestigationCase(investigationCase);
        review.setPrincipalOfficer(principalOfficer);
        review.setDecision(request.decision());
        review.setDecisionNotes(decisionNotes);

        AmlCasePrincipalReview savedReview =
                reviewRepository.saveAndFlush(review);

        boolean strRequired =
                request.decision() == PrincipalOfficerDecision.STR_REQUIRED;

        if (strRequired) {
            investigationCase.setStatus(AmlCaseStatus.REPORTING);
            investigationCase.setClosedAt(null);

            investigationCase.getAlerts().forEach(alert -> {
                if (alert.getStatus() == ComplianceAlertStatus.ESCALATED
                        || alert.getStatus() == ComplianceAlertStatus.UNDER_INVESTIGATION
                        || alert.getStatus() == ComplianceAlertStatus.OPEN) {
                    alert.setStatus(ComplianceAlertStatus.REPORTING);
                }
            });
        } else {
            investigationCase.setStatus(AmlCaseStatus.CLOSED);
            investigationCase.setClosedAt(OffsetDateTime.now());

            investigationCase.getAlerts().forEach(alert -> {
                if (alert.getStatus() == ComplianceAlertStatus.ESCALATED
                        || alert.getStatus() == ComplianceAlertStatus.UNDER_INVESTIGATION
                        || alert.getStatus() == ComplianceAlertStatus.OPEN) {
                    alert.setStatus(ComplianceAlertStatus.CLOSED);
                }
            });
        }

        caseRepository.save(investigationCase);

        AmlCaseActivity activity = new AmlCaseActivity();
        activity.setInvestigationCase(investigationCase);
        activity.setActivityType(AmlCaseActivityType.DECISION_RECORDED);
        activity.setActor(principalOfficer);
        activity.setMessage(
                "Principal Officer recorded the final case decision: "
                        + request.decision()
                        + ". Notes: " + decisionNotes
        );

        activityRepository.save(activity);

        auditLogService.logAction(
                principalOfficer.getKeycloakSubject(),
                strRequired
                        ? "AML_CASE_STR_REQUIRED"
                        : "AML_CASE_NO_STR_REQUIRED",
                "AML_INVESTIGATION_CASE",
                investigationCase.getId(),
                "Principal Officer recorded final case decision: "
                        + request.decision(),
                ipAddress
        );

        return new AmlCasePrincipalReviewResponseDto(
                savedReview.getId(),
                investigationCase.getId(),
                principalOfficer.getId(),
                principalOfficer.getEmail(),
                savedReview.getDecision(),
                savedReview.getDecisionNotes(),
                savedReview.getReviewedAt()
        );
    }

    private void validatePrincipalOfficer(User user) {
        if (user == null
                || !"ACTIVE".equalsIgnoreCase(user.getStatus())
                || !"PRINCIPAL_OFFICER".equalsIgnoreCase(user.getRole())) {
            throw new org.bank.bms.exception.AccessDeniedException(
                    "Only an active Principal Officer can record a case decision"
            );
        }
    }
}
