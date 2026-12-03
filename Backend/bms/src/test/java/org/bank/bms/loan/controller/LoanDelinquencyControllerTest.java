package org.bank.bms.loan.controller;

import org.bank.bms.loan.dto.DefaultLoanRequestDto;
import org.bank.bms.loan.dto.LoanDelinquencySummaryDto;
import org.bank.bms.loan.dto.RecoveryActionRequestDto;
import org.bank.bms.loan.entity.LoanRecoveryActionType;
import org.bank.bms.loan.service.LoanDelinquencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanDelinquencyControllerTest {
    @Mock LoanDelinquencyService service;
    LoanDelinquencyController controller;
    Jwt jwt;
    MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        controller = new LoanDelinquencyController(service);
        jwt = Jwt.withTokenValue("test-token").header("alg", "none")
                .subject("staff-subject").build();
        request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
    }

    @Test
    void getOverdueLoans_shouldForwardSearchAndPagination() {
        when(service.getOverdueLoans("Asha", 1, 10)).thenReturn(new PageImpl<LoanDelinquencySummaryDto>(List.of()));
        assertTrue(controller.getOverdueLoans("Asha", 1, 10).isEmpty());
        verify(service).getOverdueLoans("Asha", 1, 10);
    }

    @Test
    void getRecoveryActions_shouldForwardLoanId() {
        UUID loanId = UUID.randomUUID();
        when(service.getRecoveryActions(loanId)).thenReturn(List.of());
        assertTrue(controller.getRecoveryActions(loanId).isEmpty());
        verify(service).getRecoveryActions(loanId);
    }

    @Test
    void recordRecoveryAction_shouldForwardStaffSubjectAndClientIp() {
        UUID loanId = UUID.randomUUID();
        RecoveryActionRequestDto dto = new RecoveryActionRequestDto(
                LoanRecoveryActionType.CONTACT_ATTEMPT, "Called customer", null);
        controller.recordRecoveryAction(loanId, jwt, dto, request);
        verify(service).recordRecoveryAction(loanId, dto, "staff-subject", "10.0.0.1");
    }

    @Test
    void confirmDefault_shouldForwardStaffSubjectAndClientIp() {
        UUID loanId = UUID.randomUUID();
        DefaultLoanRequestDto dto = new DefaultLoanRequestDto("No payment for 90 days");
        controller.confirmDefault(loanId, jwt, dto, request);
        verify(service).confirmDefault(loanId, dto, "staff-subject", "10.0.0.1");
    }
}
