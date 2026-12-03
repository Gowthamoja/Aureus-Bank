package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.ComplianceAlertActionRequestDto;
import org.bank.bms.compliance.dto.ComplianceInvestigationRequestDto;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.bank.bms.compliance.repository.AmlInvestigationCaseRepository;
import org.bank.bms.compliance.repository.AmlCaseActivityRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ComplianceAlertServiceTest {
    @Mock ComplianceAlertRepository repository;
    @Mock AmlInvestigationCaseRepository caseRepository;
    @Mock AmlCaseActivityRepository activityRepository;
    @Mock AuditLogService auditLogService;
    private ComplianceAlertService service;
    private ComplianceAlert alert;
    private User reviewer;
    private UUID alertId;

    @BeforeEach void setUp() {
        service = new ComplianceAlertService(repository, caseRepository, activityRepository, auditLogService);
        alertId = UUID.randomUUID();
        alert = new ComplianceAlert();
        alert.setId(alertId);
        alert.setStatus(ComplianceAlertStatus.OPEN);
        reviewer = new User("reviewer-subject", "reviewer@example.com");
        reviewer.setId(UUID.randomUUID());
    }

    @Test void getAlertById_shouldReturnExistingAlert() {
        when(repository.findById(alertId)).thenReturn(Optional.of(alert));
        assertThat(service.getAlertById(alertId)).isSameAs(alert);
    }

    @Test void getAlertById_shouldThrowWhenAlertDoesNotExist() {
        when(repository.findById(alertId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getAlertById(alertId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test void investigateAlert_shouldSetStatusReviewerAndAppendTrimmedNotes() {
        alert.setInvestigationNotes("Initial note");
        when(repository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(repository.save(alert)).thenReturn(alert);
        var result = service.investigateAlert(alertId,
                new ComplianceInvestigationRequestDto("  Reviewed source documents  "), reviewer, "10.0.0.1");
        assertThat(result.getStatus()).isEqualTo(ComplianceAlertStatus.UNDER_INVESTIGATION);
        assertThat(result.getInvestigationNotes()).isEqualTo("Initial note\n\nReviewed source documents");
        assertThat(result.getReviewedBy()).isSameAs(reviewer);
        assertThat(result.getReviewedAt()).isNotNull();
        verify(auditLogService).logAction(eq("reviewer-subject"), eq("AML_ALERT_INVESTIGATION_STARTED"),
                eq("COMPLIANCE_ALERT"), eq(alertId), anyString(), eq("10.0.0.1"));
    }

    @Test void investigateAlert_shouldSetNotesWhenThereAreNoPreviousNotes() {
        when(repository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(repository.save(alert)).thenReturn(alert);
        service.investigateAlert(alertId, new ComplianceInvestigationRequestDto("  Review started  "), reviewer, "ip");
        assertThat(alert.getInvestigationNotes()).isEqualTo("Review started");
    }

    @Test void escalateAlert_shouldAppendOptionalNotesAndSetEscalatedStatus() {
        when(repository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(repository.save(alert)).thenReturn(alert);
        service.escalateAlert(alertId, new ComplianceAlertActionRequestDto("  Escalating for senior review  "), reviewer, "ip");
        assertThat(alert.getStatus()).isEqualTo(ComplianceAlertStatus.ESCALATED);
        assertThat(alert.getInvestigationNotes()).isEqualTo("Escalating for senior review");
        verify(auditLogService).logAction(eq("reviewer-subject"), eq("AML_ALERT_ESCALATED"),
                eq("COMPLIANCE_ALERT"), eq(alertId), anyString(), eq("ip"));
    }

    @Test void closeAlert_shouldAllowNullActionRequest() {
        when(repository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(repository.save(alert)).thenReturn(alert);
        service.closeAlert(alertId, null, reviewer, "ip");
        assertThat(alert.getStatus()).isEqualTo(ComplianceAlertStatus.CLOSED);
    }

    @Test void dismissAlert_shouldSetDismissedStatus() {
        when(repository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(repository.save(alert)).thenReturn(alert);
        service.dismissAlert(alertId, new ComplianceAlertActionRequestDto("Not suspicious"), reviewer, "ip");
        assertThat(alert.getStatus()).isEqualTo(ComplianceAlertStatus.DISMISSED);
        assertThat(alert.getInvestigationNotes()).isEqualTo("Not suspicious");
    }

    @Test void actionMethods_shouldRejectClosedDismissedEscalatedAndReportingAlerts() {
        for (ComplianceAlertStatus status : new ComplianceAlertStatus[]{
                ComplianceAlertStatus.CLOSED, ComplianceAlertStatus.DISMISSED,
                ComplianceAlertStatus.ESCALATED, ComplianceAlertStatus.REPORTING,
                ComplianceAlertStatus.STR_SUBMITTED}) {
            alert.setStatus(status);
            when(repository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
            assertThatThrownBy(() -> service.closeAlert(alertId, null, reviewer, "ip"))
                    .isInstanceOf(IllegalStateException.class);
            reset(repository);
        }
        verifyNoInteractions(auditLogService);
    }
}
