package org.bank.bms.compliance.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.compliance.dto.PrincipalOfficerDecisionRequestDto;
import org.bank.bms.compliance.entity.*;
import org.bank.bms.compliance.service.PrincipalOfficerService;
import org.bank.bms.compliance.service.StrReportService;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.List;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PrincipalOfficerControllerTest {
    @Mock PrincipalOfficerService principalOfficerService;
    @Mock StrReportService strReportService;
    @Mock UserRepository userRepository;
    @Mock EmployeeRepository employeeRepository;
    @Mock HttpServletRequest request;
    private PrincipalOfficerController controller;
    private User officer;
    private ComplianceAlert alert;
    private PrincipalOfficerReview review;
    private Jwt jwt;

    @BeforeEach void setUp() {
        controller = new PrincipalOfficerController(principalOfficerService, strReportService,
                userRepository, employeeRepository);
        officer = new User("principal-subject", "principal@example.com");
        officer.setId(UUID.randomUUID());
        alert = new ComplianceAlert();
        alert.setId(UUID.randomUUID());
        alert.setStatus(ComplianceAlertStatus.ESCALATED);
        review = new PrincipalOfficerReview();
        review.setId(UUID.randomUUID());
        review.setComplianceAlert(alert);
        review.setPrincipalOfficer(officer);
        review.setDecision(PrincipalOfficerDecision.STR_REQUIRED);
        review.setDecisionNotes("Reasoned decision");
        review.setReviewedAt(OffsetDateTime.now());
        jwt = Jwt.withTokenValue("token").header("alg", "none").subject("principal-subject").build();
    }

    @Test void recordDecision_shouldMapReviewAndUseEmailWhenEmployeeProfileIsMissing() {
        when(userRepository.findByKeycloakSubject("principal-subject")).thenReturn(Optional.of(officer));
        when(request.getRemoteAddr()).thenReturn("10.1.1.1");
        when(principalOfficerService.recordDecision(eq(alert.getId()), any(), eq(officer), eq("10.1.1.1")))
                .thenReturn(review);
        when(employeeRepository.findByUserId(officer.getId())).thenReturn(Optional.empty());
        var result = controller.recordDecision(alert.getId(),
                new PrincipalOfficerDecisionRequestDto(PrincipalOfficerDecision.STR_REQUIRED, "Reasoned decision"),
                jwt, request);
        assertThat(result.id()).isEqualTo(review.getId());
        assertThat(result.principalOfficerName()).isEqualTo("principal@example.com");
        assertThat(result.complianceAlertId()).isEqualTo(alert.getId());
    }


    @Test void getPendingStrDraftAlerts_shouldUseAuthenticatedPrincipalOfficer() {
        var customer = new org.bank.bms.user.entity.Customer();
        customer.setId(UUID.randomUUID());
        customer.setFirstName("Asha");
        customer.setLastName("Rao");
        alert.setCustomer(customer);
        var tx = new org.bank.bms.transaction.entity.Transaction();
        tx.setId(UUID.randomUUID());
        alert.setTriggeringTransaction(tx);
        alert.setAlertType(AmlAlertType.HIGH_TRANSACTION_FREQUENCY);
        alert.setDescription("Frequency rule");
        alert.setStatus(ComplianceAlertStatus.REPORTING);

        when(userRepository.findByKeycloakSubject("principal-subject"))
                .thenReturn(Optional.of(officer));
        when(principalOfficerService.getPendingStrDraftAlerts(eq(officer), any()))
                .thenReturn(new PageImpl<>(List.of(alert), PageRequest.of(0, 20), 1));

        var result = controller.getPendingStrDraftAlerts(jwt, PageRequest.of(0, 20));

        assertThat(result.getTotalElements()).isEqualTo(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(alert.getId());
        assertThat(result.getContent().get(0).status()).isEqualTo(ComplianceAlertStatus.REPORTING);
        verify(principalOfficerService).getPendingStrDraftAlerts(officer, PageRequest.of(0, 20));
    }

    @Test void getEscalatedAlertById_shouldMapAlertCustomerAndStatus() {
        var customer = new org.bank.bms.user.entity.Customer();
        customer.setId(UUID.randomUUID());
        customer.setFirstName("Asha");
        customer.setLastName("Rao");
        alert.setCustomer(customer);
        var tx = new org.bank.bms.transaction.entity.Transaction();
        tx.setId(UUID.randomUUID());
        alert.setTriggeringTransaction(tx);
        alert.setAlertType(AmlAlertType.HIGH_TRANSACTION_FREQUENCY);
        alert.setDescription("Frequency rule");
        when(principalOfficerService.getEscalatedAlertById(alert.getId())).thenReturn(alert);
        var result = controller.getEscalatedAlertById(alert.getId());
        assertThat(result.customerName()).isEqualTo("Asha Rao");
        assertThat(result.status()).isEqualTo(ComplianceAlertStatus.ESCALATED);
    }
}
