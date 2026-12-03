package org.bank.bms.compliance.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.bank.bms.compliance.dto.ComplianceInvestigationRequestDto;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.entity.AmlAlertType;
import org.bank.bms.compliance.service.ComplianceAlertService;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ComplianceAlertControllerTest {
    @Mock ComplianceAlertService service;
    @Mock UserRepository userRepository;
    @Mock HttpServletRequest request;
    private ComplianceAlertController controller;
    private User reviewer;
    private ComplianceAlert alert;

    @BeforeEach void setUp() {
        controller = new ComplianceAlertController(service, userRepository);
        reviewer = new User("reviewer-subject", "reviewer@example.com");
        reviewer.setId(UUID.randomUUID());
        Customer customer = new Customer(reviewer, "  Anika ", " Rao  ", null, null, null, null, null);
        customer.setId(UUID.randomUUID());
        Transaction transaction = new Transaction();
        transaction.setId(UUID.randomUUID());
        alert = new ComplianceAlert();
        alert.setId(UUID.randomUUID());
        alert.setCustomer(customer);
        alert.setTriggeringTransaction(transaction);
        alert.setAlertType(AmlAlertType.HIGH_CUMULATIVE_ACTIVITY);
        alert.setDescription("High activity");
        alert.setStatus(ComplianceAlertStatus.OPEN);
    }

    @Test void getAllAlerts_shouldReturnPagedResponseDtos() {
        var pageable = PageRequest.of(0, 10);
        when(service.getAllAlerts(pageable)).thenReturn(new PageImpl<>(List.of(alert), pageable, 1));
        var result = controller.getAllAlerts(null, pageable);
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).customerName()).isEqualTo("Anika Rao");
        assertThat(result.getContent().get(0).triggeringTransactionId()).isEqualTo(alert.getTriggeringTransaction().getId());
    }

    @Test void getAllAlerts_shouldUseStatusFilterWhenProvided() {
        var pageable = PageRequest.of(0, 10);
        when(service.getAlertsByStatus(ComplianceAlertStatus.OPEN, pageable))
                .thenReturn(new PageImpl<>(List.of(alert), pageable, 1));
        assertThat(controller.getAllAlerts(ComplianceAlertStatus.OPEN, pageable).getTotalElements()).isEqualTo(1);
        verify(service).getAlertsByStatus(ComplianceAlertStatus.OPEN, pageable);
    }

    @Test void investigateAlert_shouldResolveReviewerAndForwardClientIp() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("reviewer-subject").build();
        when(userRepository.findByKeycloakSubject("reviewer-subject")).thenReturn(Optional.of(reviewer));
        when(request.getRemoteAddr()).thenReturn("192.168.1.10");
        when(service.investigateAlert(eq(alert.getId()), any(), eq(reviewer), eq("192.168.1.10")))
                .thenReturn(alert);
        var result = controller.investigateAlert(alert.getId(),
                new ComplianceInvestigationRequestDto("Checked documents"), jwt, request);
        assertThat(result.id()).isEqualTo(alert.getId());
        assertThat(result.customerName()).isEqualTo("Anika Rao");
    }
}
