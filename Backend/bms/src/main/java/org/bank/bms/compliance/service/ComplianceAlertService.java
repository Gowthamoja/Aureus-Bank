package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.ComplianceAlertActionRequestDto;
import org.bank.bms.compliance.dto.ComplianceInvestigationRequestDto;
import org.bank.bms.compliance.entity.AmlCaseActivity;
import org.bank.bms.compliance.entity.AmlCaseActivityType;
import org.bank.bms.compliance.entity.AmlCaseStatus;
import org.bank.bms.compliance.entity.AmlInvestigationCase;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.repository.AmlCaseActivityRepository;
import org.bank.bms.compliance.repository.AmlInvestigationCaseRepository;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class ComplianceAlertService {

    private final ComplianceAlertRepository complianceAlertRepository;
    private final AmlInvestigationCaseRepository caseRepository;
    private final AmlCaseActivityRepository activityRepository;
    private final AuditLogService auditLogService;

    public ComplianceAlertService(
            ComplianceAlertRepository complianceAlertRepository,
            AmlInvestigationCaseRepository caseRepository,
            AmlCaseActivityRepository activityRepository,
            AuditLogService auditLogService
    ) {
        this.complianceAlertRepository = complianceAlertRepository;
        this.caseRepository = caseRepository;
        this.activityRepository = activityRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<ComplianceAlert> getAllAlerts(Pageable pageable) {
        return complianceAlertRepository
                .findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional(readOnly = true)
    public Page<ComplianceAlert> getAlertsByStatus(
            ComplianceAlertStatus status,
            Pageable pageable
    ) {
        return complianceAlertRepository
                .findByStatusOrderByCreatedAtDesc(status, pageable);
    }

    @Transactional(readOnly = true)
    public ComplianceAlert getAlertById(UUID alertId) {
        return findAlert(alertId);
    }

    @Transactional
    public ComplianceAlert investigateAlert(
            UUID alertId,
            ComplianceInvestigationRequestDto request,
            User reviewer,
            String ipAddress
    ) {
        ComplianceAlert alert = findAlertForUpdate(alertId);
        validateActionAllowed(alert);

        appendNotes(alert, request.investigationNotes());

        alert.setStatus(ComplianceAlertStatus.UNDER_INVESTIGATION);
        updateReviewer(alert, reviewer);

        ComplianceAlert savedAlert =
                complianceAlertRepository.save(alert);

        updateLinkedCase(
                savedAlert,
                reviewer,
                AmlCaseActivityType.ALERT_INVESTIGATION_STARTED,
                "Investigation started for alert " + savedAlert.getId(),
                AmlCaseStatus.UNDER_INVESTIGATION
        );

        logComplianceAction(
                reviewer,
                "AML_ALERT_INVESTIGATION_STARTED",
                savedAlert,
                "Started investigation of AML alert",
                ipAddress
        );

        return savedAlert;
    }

    @Transactional
    public ComplianceAlert escalateAlert(
            UUID alertId,
            ComplianceAlertActionRequestDto request,
            User reviewer,
            String ipAddress
    ) {
        ComplianceAlert alert = findAlertForUpdate(alertId);
        validateActionAllowed(alert);

        if (request != null) {
            appendNotes(alert, request.notes());
        }

        alert.setStatus(ComplianceAlertStatus.ESCALATED);
        updateReviewer(alert, reviewer);

        ComplianceAlert savedAlert =
                complianceAlertRepository.save(alert);

        updateLinkedCase(
                savedAlert,
                reviewer,
                AmlCaseActivityType.ESCALATED,
                "Alert " + savedAlert.getId()
                        + " escalated for Principal Officer review",
                AmlCaseStatus.ESCALATED
        );

        logComplianceAction(
                reviewer,
                "AML_ALERT_ESCALATED",
                savedAlert,
                "Escalated AML alert for further review",
                ipAddress
        );

        return savedAlert;
    }

    @Transactional
    public ComplianceAlert closeAlert(
            UUID alertId,
            ComplianceAlertActionRequestDto request,
            User reviewer,
            String ipAddress
    ) {
        ComplianceAlert alert = findAlertForUpdate(alertId);
        validateActionAllowed(alert);

        if (request != null) {
            appendNotes(alert, request.notes());
        }

        alert.setStatus(ComplianceAlertStatus.CLOSED);
        updateReviewer(alert, reviewer);

        ComplianceAlert savedAlert =
                complianceAlertRepository.save(alert);

        updateLinkedCase(
                savedAlert,
                reviewer,
                AmlCaseActivityType.ALERT_CLOSED,
                "Alert " + savedAlert.getId()
                        + " was closed. The investigation case remains open.",
                null
        );

        logComplianceAction(
                reviewer,
                "AML_ALERT_CLOSED",
                savedAlert,
                "Closed AML alert after review",
                ipAddress
        );

        return savedAlert;
    }

    @Transactional
    public ComplianceAlert dismissAlert(
            UUID alertId,
            ComplianceAlertActionRequestDto request,
            User reviewer,
            String ipAddress
    ) {
        ComplianceAlert alert = findAlertForUpdate(alertId);
        validateActionAllowed(alert);

        if (request != null) {
            appendNotes(alert, request.notes());
        }

        alert.setStatus(ComplianceAlertStatus.DISMISSED);
        updateReviewer(alert, reviewer);

        ComplianceAlert savedAlert =
                complianceAlertRepository.save(alert);

        updateLinkedCase(
                savedAlert,
                reviewer,
                AmlCaseActivityType.ALERT_DISMISSED,
                "Alert " + savedAlert.getId()
                        + " was dismissed. The investigation case remains open.",
                null
        );

        logComplianceAction(
                reviewer,
                "AML_ALERT_DISMISSED",
                savedAlert,
                "Dismissed AML alert after review",
                ipAddress
        );

        return savedAlert;
    }

    private void updateLinkedCase(
            ComplianceAlert alert,
            User reviewer,
            AmlCaseActivityType activityType,
            String message,
            AmlCaseStatus targetStatus
    ) {
        if (alert.getInvestigationCase() == null) {
            return;
        }

        UUID caseId = alert.getInvestigationCase().getId();

        AmlInvestigationCase investigationCase =
                caseRepository.findByIdForUpdate(caseId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Linked AML investigation case not found"
                                )
                        );

        AmlCaseStatus currentStatus = investigationCase.getStatus();

        if (currentStatus == AmlCaseStatus.CLOSED
                || currentStatus == AmlCaseStatus.DISMISSED
                || currentStatus == AmlCaseStatus.STR_SUBMITTED) {
            throw new IllegalStateException(
                    "The linked investigation case is already in a terminal state"
            );
        }

        if (targetStatus != null
                && currentStatus != AmlCaseStatus.ESCALATED
                && currentStatus != AmlCaseStatus.REPORTING) {

            investigationCase.setStatus(targetStatus);
            caseRepository.save(investigationCase);
        }

        AmlCaseActivity activity = new AmlCaseActivity();
        activity.setInvestigationCase(investigationCase);
        activity.setActivityType(activityType);
        activity.setMessage(message);
        activity.setActor(reviewer);
        activity.setRelatedAlertId(alert.getId());

        activityRepository.save(activity);
    }

    private ComplianceAlert findAlert(UUID alertId) {
        return complianceAlertRepository
                .findById(alertId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Compliance alert not found"
                        )
                );
    }

    private ComplianceAlert findAlertForUpdate(UUID alertId) {
        return complianceAlertRepository
                .findByIdForUpdate(alertId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Compliance alert not found"
                        )
                );
    }

    private void validateActionAllowed(ComplianceAlert alert) {
        if (alert.getStatus() == ComplianceAlertStatus.CLOSED
                || alert.getStatus() == ComplianceAlertStatus.DISMISSED
                || alert.getStatus() == ComplianceAlertStatus.ESCALATED
                || alert.getStatus() == ComplianceAlertStatus.REPORTING
                || alert.getStatus() == ComplianceAlertStatus.STR_SUBMITTED) {

            throw new IllegalStateException(
                    "No further actions are allowed for this alert"
            );
        }
    }

    private void appendNotes(
            ComplianceAlert alert,
            String notes
    ) {
        if (notes == null || notes.isBlank()) {
            return;
        }

        String existingNotes = alert.getInvestigationNotes();

        if (existingNotes == null || existingNotes.isBlank()) {
            alert.setInvestigationNotes(notes.trim());
        } else {
            alert.setInvestigationNotes(
                    existingNotes + "\n\n" + notes.trim()
            );
        }
    }

    private void updateReviewer(
            ComplianceAlert alert,
            User reviewer
    ) {
        alert.setReviewedBy(reviewer);
        alert.setReviewedAt(OffsetDateTime.now());
    }

    private void logComplianceAction(
            User reviewer,
            String action,
            ComplianceAlert alert,
            String description,
            String ipAddress
    ) {
        auditLogService.logAction(
                reviewer.getKeycloakSubject(),
                action,
                "COMPLIANCE_ALERT",
                alert.getId(),
                description,
                ipAddress
        );
    }
}
