package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.PrincipalOfficerDecisionRequestDto;
import org.bank.bms.compliance.entity.*;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.bank.bms.compliance.repository.PrincipalOfficerReviewRepository;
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
class PrincipalOfficerServiceTest {
    @Mock ComplianceAlertRepository alertRepository;
    @Mock PrincipalOfficerReviewRepository reviewRepository;
    @Mock AuditLogService auditLogService;
    private PrincipalOfficerService service;
    private ComplianceAlert alert;
    private User officer;
    private UUID alertId;

    @BeforeEach void setUp() {
        service = new PrincipalOfficerService(alertRepository, reviewRepository, auditLogService);
        alertId = UUID.randomUUID();
        alert = new ComplianceAlert();
        alert.setId(alertId);
        alert.setStatus(ComplianceAlertStatus.ESCALATED);
        officer = new User("principal-subject", "principal@example.com");
        officer.setId(UUID.randomUUID());
    }

    @Test void getEscalatedAlertById_shouldReturnEscalatedAlert() {
        when(alertRepository.findById(alertId)).thenReturn(Optional.of(alert));
        assertThat(service.getEscalatedAlertById(alertId)).isSameAs(alert);
    }

    @Test void getEscalatedAlertById_shouldRejectAlertNotEscalated() {
        alert.setStatus(ComplianceAlertStatus.OPEN);
        when(alertRepository.findById(alertId)).thenReturn(Optional.of(alert));
        assertThatThrownBy(() -> service.getEscalatedAlertById(alertId))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test void recordDecision_shouldMoveAlertToReportingWhenStrRequired() {
        when(alertRepository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(reviewRepository.existsByComplianceAlert_Id(alertId)).thenReturn(false);
        when(reviewRepository.save(any(PrincipalOfficerReview.class))).thenAnswer(inv -> {
            PrincipalOfficerReview saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        PrincipalOfficerDecisionRequestDto request = new PrincipalOfficerDecisionRequestDto(
                PrincipalOfficerDecision.STR_REQUIRED, "  Suspicious activity confirmed  ");
        PrincipalOfficerReview result = service.recordDecision(alertId, request, officer, "ip");
        assertThat(result.getDecision()).isEqualTo(PrincipalOfficerDecision.STR_REQUIRED);
        assertThat(result.getDecisionNotes()).isEqualTo("Suspicious activity confirmed");
        assertThat(result.getPrincipalOfficer()).isSameAs(officer);
        assertThat(alert.getStatus()).isEqualTo(ComplianceAlertStatus.REPORTING);
        verify(alertRepository).save(alert);
        verify(auditLogService).logAction(eq("principal-subject"), eq("AML_STR_REQUIRED"),
                eq("PRINCIPAL_OFFICER_REVIEW"), any(), anyString(), eq("ip"));
    }

    @Test void recordDecision_shouldCloseAlertWhenNoStrRequired() {
        when(alertRepository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(reviewRepository.existsByComplianceAlert_Id(alertId)).thenReturn(false);
        when(reviewRepository.save(any(PrincipalOfficerReview.class))).thenAnswer(inv -> {
            PrincipalOfficerReview saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });
        service.recordDecision(alertId,
                new PrincipalOfficerDecisionRequestDto(PrincipalOfficerDecision.NO_STR_REQUIRED, "No suspicious basis"),
                officer, "ip");
        assertThat(alert.getStatus()).isEqualTo(ComplianceAlertStatus.CLOSED);
        verify(auditLogService).logAction(eq("principal-subject"), eq("AML_NO_STR_REQUIRED"),
                eq("PRINCIPAL_OFFICER_REVIEW"), any(), anyString(), eq("ip"));
    }

    @Test void recordDecision_shouldRejectAlertThatIsNotEscalated() {
        alert.setStatus(ComplianceAlertStatus.OPEN);
        when(alertRepository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        assertThatThrownBy(() -> service.recordDecision(alertId,
                new PrincipalOfficerDecisionRequestDto(PrincipalOfficerDecision.STR_REQUIRED, "notes"), officer, "ip"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(reviewRepository, auditLogService);
    }

    @Test void recordDecision_shouldRejectDuplicateReview() {
        when(alertRepository.findByIdForUpdate(alertId)).thenReturn(Optional.of(alert));
        when(reviewRepository.existsByComplianceAlert_Id(alertId)).thenReturn(true);
        assertThatThrownBy(() -> service.recordDecision(alertId,
                new PrincipalOfficerDecisionRequestDto(PrincipalOfficerDecision.STR_REQUIRED, "notes"), officer, "ip"))
                .isInstanceOf(IllegalStateException.class);
        verify(reviewRepository, never()).save(any());
    }

    @Test void recordDecision_shouldThrowWhenAlertIsMissing() {
        when(alertRepository.findByIdForUpdate(alertId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.recordDecision(alertId,
                new PrincipalOfficerDecisionRequestDto(PrincipalOfficerDecision.STR_REQUIRED, "notes"), officer, "ip"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
