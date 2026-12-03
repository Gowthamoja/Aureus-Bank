package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.compliance.dto.*;
import org.bank.bms.compliance.entity.*;
import org.bank.bms.compliance.repository.AmlCaseActivityRepository;
import org.bank.bms.compliance.repository.AmlInvestigationCaseRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class AmlInvestigationCaseService {

    private final AmlInvestigationCaseRepository caseRepository;
    private final AmlCaseActivityRepository activityRepository;
    private final UserRepository userRepository;
    private final EmployeeRepository employeeRepository;
    private final TransactionRepository transactionRepository;
    private final AuditLogService auditLogService;

    public AmlInvestigationCaseService(
            AmlInvestigationCaseRepository caseRepository,
            AmlCaseActivityRepository activityRepository,
            UserRepository userRepository,
            EmployeeRepository employeeRepository,
            TransactionRepository transactionRepository,
            AuditLogService auditLogService
    ) {
        this.caseRepository = caseRepository;
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
        this.employeeRepository = employeeRepository;
        this.transactionRepository = transactionRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<AmlInvestigationCaseSummaryDto> getCases(
            AmlCaseStatus status,
            String search,
            Pageable pageable
    ) {
        String normalizedSearch =
                search == null || search.isBlank()
                        ? ""
                        : search.trim();

        return caseRepository.findCaseSummaries(
                status,
                normalizedSearch,
                pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<AmlInvestigationCaseSummaryDto> getCasesEscalatedBy(
            User actor,
            AmlCaseStatus status,
            String search,
            Pageable pageable
    ) {
        if (actor == null
                || !"ACTIVE".equalsIgnoreCase(actor.getStatus())
                || !"COMPLIANCE_OFFICER".equalsIgnoreCase(actor.getRole())) {
            throw new org.bank.bms.exception.AccessDeniedException(
                    "Only an active Compliance Officer can view their escalated cases"
            );
        }

        String normalizedSearch = search == null || search.isBlank()
                ? ""
                : search.trim();

        return caseRepository.findCaseSummariesEscalatedByActor(
                status,
                normalizedSearch,
                actor.getId(),
                pageable
        );
    }

    @Transactional(readOnly = true)
    public AmlInvestigationCaseResponseDto getCaseDetails(UUID caseId) {
        AmlInvestigationCase investigationCase =
                caseRepository.findDetailedById(caseId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "AML investigation case not found"
                                )
                        );

        Customer customer = investigationCase.getCustomer();

        String customerName = (
                nullToEmpty(customer.getFirstName()) + " "
                        + nullToEmpty(customer.getLastName())
        ).trim();

        List<AmlCaseAlertResponseDto> alertDtos =
                investigationCase.getAlerts()
                        .stream()
                        .sorted(Comparator.comparing(
                                ComplianceAlert::getCreatedAt,
                                Comparator.nullsLast(Comparator.reverseOrder())
                        ))
                        .map(alert -> new AmlCaseAlertResponseDto(
                                alert.getId(),
                                alert.getAlertType(),
                                alert.getDescription(),
                                alert.getStatus(),
                                alert.getTriggeringTransaction().getId(),
                                alert.getCreatedAt()
                        ))
                        .toList();

        List<AmlCaseTransactionResponseDto> transactionDtos =
                transactionRepository.findCustomerTransactionHistory(
                                customer.getId(),
                                PageRequest.of(0, 100)
                        )
                        .getContent()
                        .stream()
                        .map(this::toTransactionDto)
                        .toList();

        List<AmlCaseActivity> activities =
                activityRepository
                        .findTop100ByInvestigationCase_IdOrderByCreatedAtDesc(
                                caseId
                        );

        Set<UUID> actorIds = activities.stream()
                .map(AmlCaseActivity::getActor)
                .filter(Objects::nonNull)
                .map(User::getId)
                .collect(java.util.stream.Collectors.toSet());

        Map<UUID, Employee> employeesByUserId = actorIds.isEmpty()
                ? Collections.emptyMap()
                : employeeRepository.findAllByUser_IdIn(actorIds).stream()
                .collect(java.util.stream.Collectors.toMap(
                        employee -> employee.getUser().getId(),
                        employee -> employee,
                        (first, ignored) -> first
                ));

        List<AmlCaseActivityResponseDto> activityDtos = activities.stream()
                .map(activity -> {
                    User actor = activity.getActor();
                    Employee employee = actor == null
                            ? null
                            : employeesByUserId.get(actor.getId());
                    String employeeName = employee == null
                            ? nullToEmpty(actor == null ? null : actor.getEmail())
                            : (nullToEmpty(employee.getFirstName()) + " "
                            + nullToEmpty(employee.getLastName())).trim();
                    if (employeeName.isBlank()) {
                        employeeName = actor == null ? "System" : actor.getEmail();
                    }

                    return new AmlCaseActivityResponseDto(
                            activity.getId(),
                            activity.getActivityType(),
                            activity.getMessage(),
                            actor == null ? null : actor.getId(),
                            employeeName,
                            actor == null ? null : actor.getEmail(),
                            actor == null ? "SYSTEM" : actor.getRole(),
                            activity.getRelatedAlertId(),
                            activity.getCreatedAt()
                    );
                })
                .toList();

        return new AmlInvestigationCaseResponseDto(
                investigationCase.getId(),
                investigationCase.getCaseReference(),
                customer.getId(),
                customerName,
                customer.getUser().getEmail(),
                customer.getPhone(),
                investigationCase.getStatus(),
                investigationCase.getPriority(),
                investigationCase.getAssignedTo() != null
                        ? investigationCase.getAssignedTo().getId()
                        : null,
                investigationCase.getAssignedTo() != null
                        ? investigationCase.getAssignedTo().getEmail()
                        : null,
                investigationCase.getOpenedBy() != null
                        ? investigationCase.getOpenedBy().getId()
                        : null,
                investigationCase.getCreatedAt(),
                investigationCase.getUpdatedAt(),
                investigationCase.getClosedAt(),
                investigationCase.getVersion(),
                investigationCase.getPrincipalOfficerReview() != null,
                alertDtos,
                transactionDtos,
                activityDtos
        );
    }

    @Transactional
    public AmlInvestigationCaseResponseDto assignCase(
            UUID caseId,
            AmlCaseAssignmentRequestDto request,
            User actor,
            String ipAddress
    ) {
        validateComplianceOfficer(actor);

        AmlInvestigationCase investigationCase =
                findCaseForUpdate(caseId);

        ensureCaseAcceptsInvestigationChanges(investigationCase);

        User assignee = userRepository.findById(request.userId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Selected investigator was not found"
                        )
                );

        if (!"ACTIVE".equalsIgnoreCase(assignee.getStatus())) {
            throw new IllegalArgumentException(
                    "An inactive user cannot be assigned to an AML case"
            );
        }

        if (!"COMPLIANCE_OFFICER".equalsIgnoreCase(assignee.getRole())) {
            throw new IllegalArgumentException(
                    "Only an active Compliance Officer can be assigned as investigator"
            );
        }

        String previousAssignee = investigationCase.getAssignedTo() == null
                ? "Unassigned"
                : investigationCase.getAssignedTo().getEmail();

        investigationCase.setAssignedTo(assignee);

        if (investigationCase.getStatus() == AmlCaseStatus.OPEN) {
            investigationCase.setStatus(
                    AmlCaseStatus.UNDER_INVESTIGATION
            );
        }

        AmlInvestigationCase saved =
                caseRepository.saveAndFlush(investigationCase);

        recordActivity(
                saved,
                AmlCaseActivityType.ASSIGNED,
                "Case assignment changed from "
                        + previousAssignee + " to " + assignee.getEmail(),
                actor,
                null
        );

        audit(
                actor,
                "AML_CASE_ASSIGNED",
                saved,
                "AML investigation case assigned to " + assignee.getEmail(),
                ipAddress
        );

        return getCaseDetails(saved.getId());
    }

    @Transactional
    public AmlInvestigationCaseResponseDto addNote(
            UUID caseId,
            AmlCaseNoteRequestDto request,
            User actor,
            String ipAddress
    ) {
        validateComplianceOfficer(actor);

        AmlInvestigationCase investigationCase =
                findCaseForUpdate(caseId);

        ensureCaseAcceptsInvestigationChanges(investigationCase);

        String note = request.note().trim();

        if (note.isEmpty()) {
            throw new IllegalArgumentException(
                    "Investigation note cannot be empty"
            );
        }

        recordActivity(
                investigationCase,
                AmlCaseActivityType.NOTE_ADDED,
                note,
                actor,
                null
        );

        audit(
                actor,
                "AML_CASE_NOTE_ADDED",
                investigationCase,
                "Investigation note added to AML case",
                ipAddress
        );

        return getCaseDetails(investigationCase.getId());
    }

    @Transactional
    public AmlInvestigationCaseResponseDto escalateCase(
            UUID caseId,
            AmlCaseEscalationRequestDto request,
            User actor,
            String ipAddress
    ) {
        validateComplianceOfficer(actor);

        AmlInvestigationCase investigationCase = findCaseForUpdate(caseId);
        AmlCaseStatus currentStatus = investigationCase.getStatus();

        if (currentStatus != AmlCaseStatus.OPEN
                && currentStatus != AmlCaseStatus.UNDER_INVESTIGATION) {
            throw new IllegalStateException(
                    "Only open or actively investigated cases can be escalated"
            );
        }

        if (investigationCase.getPrincipalOfficerReview() != null) {
            throw new IllegalStateException(
                    "A case with a Principal Officer decision cannot be escalated again"
            );
        }

        boolean hasActiveAlert = investigationCase.getAlerts().stream()
                .anyMatch(alert ->
                        alert.getStatus() == ComplianceAlertStatus.OPEN
                                || alert.getStatus() == ComplianceAlertStatus.UNDER_INVESTIGATION
                );

        if (!hasActiveAlert) {
            throw new IllegalStateException(
                    "This case has no active alerts available for escalation"
            );
        }

        String summary = request.investigationSummary().trim();
        String recommendation = request.recommendation().trim();

        if (summary.isEmpty() || recommendation.isEmpty()) {
            throw new IllegalArgumentException(
                    "Investigation summary and recommendation are required"
            );
        }

        investigationCase.setStatus(AmlCaseStatus.ESCALATED);

        investigationCase.getAlerts().forEach(alert -> {
            if (alert.getStatus() == ComplianceAlertStatus.OPEN
                    || alert.getStatus() == ComplianceAlertStatus.UNDER_INVESTIGATION) {
                alert.setStatus(ComplianceAlertStatus.ESCALATED);
                alert.setReviewedBy(actor);
                alert.setReviewedAt(java.time.OffsetDateTime.now());
            }
        });

        AmlInvestigationCase saved = caseRepository.saveAndFlush(investigationCase);

        recordActivity(
                saved,
                AmlCaseActivityType.ESCALATED,
                "Case escalated to the Principal Officer. Investigation summary: "
                        + summary
                        + "\nRecommendation: "
                        + recommendation,
                actor,
                null
        );

        audit(
                actor,
                "AML_CASE_ESCALATED",
                saved,
                "AML investigation case escalated to the Principal Officer",
                ipAddress
        );

        return getCaseDetails(saved.getId());
    }

    private AmlCaseTransactionResponseDto toTransactionDto(
            Transaction transaction
    ) {
        return new AmlCaseTransactionResponseDto(
                transaction.getId(),
                transaction.getTransactionType(),
                transaction.getFromAccount() != null
                        ? transaction.getFromAccount().getAccountNumber()
                        : null,
                transaction.getToAccount() != null
                        ? transaction.getToAccount().getAccountNumber()
                        : null,
                transaction.getAmount(),
                transaction.getStatus(),
                transaction.getFraudScore(),
                transaction.getFraudStatus(),
                transaction.getCreatedAt(),
                transaction.getCompletedAt()
        );
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private AmlInvestigationCase findCaseForUpdate(UUID caseId) {
        return caseRepository.findByIdForUpdate(caseId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "AML investigation case not found"
                        )
                );
    }

    private void validateComplianceOfficer(User actor) {
        if (actor == null
                || !"ACTIVE".equalsIgnoreCase(actor.getStatus())
                || !"COMPLIANCE_OFFICER".equalsIgnoreCase(actor.getRole())) {
            throw new org.bank.bms.exception.AccessDeniedException(
                    "Only an active Compliance Officer can perform this action"
            );
        }
    }

    private void ensureCaseAcceptsInvestigationChanges(
            AmlInvestigationCase investigationCase
    ) {
        AmlCaseStatus status = investigationCase.getStatus();

        if (status == AmlCaseStatus.ESCALATED
                || status == AmlCaseStatus.REPORTING
                || status == AmlCaseStatus.CLOSED
                || status == AmlCaseStatus.DISMISSED
                || status == AmlCaseStatus.STR_SUBMITTED) {
            throw new IllegalStateException(
                    "This case is no longer accepting Compliance Officer investigation changes"
            );
        }
    }

    private void recordActivity(
            AmlInvestigationCase investigationCase,
            AmlCaseActivityType activityType,
            String message,
            User actor,
            UUID relatedAlertId
    ) {
        AmlCaseActivity activity = new AmlCaseActivity();
        activity.setInvestigationCase(investigationCase);
        activity.setActivityType(activityType);
        activity.setMessage(message);
        activity.setActor(actor);
        activity.setRelatedAlertId(relatedAlertId);

        activityRepository.save(activity);
    }

    private void audit(
            User actor,
            String action,
            AmlInvestigationCase investigationCase,
            String description,
            String ipAddress
    ) {
        auditLogService.logAction(
                actor.getKeycloakSubject(),
                action,
                "AML_INVESTIGATION_CASE",
                investigationCase.getId(),
                description,
                ipAddress
        );
    }
}
