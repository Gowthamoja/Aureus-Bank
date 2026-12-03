package org.bank.bms.loan.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.loan.repository.LoanLatePaymentChargeRepository;
import org.bank.bms.loan.repository.LoanRecoveryActionRepository;
import org.bank.bms.loan.repository.LoanRepaymentScheduleRepository;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanDelinquencyServiceTest {

    @Mock private LoanRepository loanRepository;
    @Mock private LoanRepaymentScheduleRepository scheduleRepository;
    @Mock private LoanLatePaymentChargeRepository latePaymentChargeRepository;
    @Mock private LoanRecoveryActionRepository recoveryActionRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private ApplicationEventPublisher eventPublisher;

    private LoanDelinquencyService service;

    @BeforeEach
    void setUp() {
        service = createService(90, new BigDecimal("2.00"));
    }

    @Test
    void getOverdueLoans_shouldRejectNegativePageNumber() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getOverdueLoans(null, -1, 20));
        verifyNoInteractions(loanRepository);
    }

    @Test
    void getOverdueLoans_shouldRejectPageSizeOutsideAllowedRange() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getOverdueLoans(null, 0, 101));
        verifyNoInteractions(loanRepository);
    }

    @Test
    void getOverdueLoans_shouldUseUnfilteredQueryWhenSearchIsNull() {
        when(loanRepository.findLoansWithOverdueSchedules(
                any(LocalDate.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.getOverdueLoans(null, 0, 20);

        verify(loanRepository).findLoansWithOverdueSchedules(
                any(LocalDate.class), any(Pageable.class));
        verify(loanRepository, never()).searchLoansWithOverdueSchedules(
                anyString(), any(LocalDate.class), any(Pageable.class));
    }

    @Test
    void getOverdueLoans_shouldUseUnfilteredQueryWhenSearchIsBlank() {
        when(loanRepository.findLoansWithOverdueSchedules(
                any(LocalDate.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.getOverdueLoans("   ", 0, 20);

        verify(loanRepository).findLoansWithOverdueSchedules(
                any(LocalDate.class), any(Pageable.class));
        verify(loanRepository, never()).searchLoansWithOverdueSchedules(
                anyString(), any(LocalDate.class), any(Pageable.class));
    }

    @Test
    void getOverdueLoans_shouldTrimAndUseSearchQueryWhenSearchIsProvided() {
        when(loanRepository.searchLoansWithOverdueSchedules(
                anyString(), any(LocalDate.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        service.getOverdueLoans("  Gowtham  ", 0, 20);

        verify(loanRepository).searchLoansWithOverdueSchedules(
                eq("Gowtham"), any(LocalDate.class), any(Pageable.class));
        verify(loanRepository, never()).findLoansWithOverdueSchedules(
                any(LocalDate.class), any(Pageable.class));
    }

    @Test
    void constructor_shouldRejectNonPositiveDefaultReviewDays() {
        assertThrows(IllegalArgumentException.class,
                () -> createService(0, new BigDecimal("2.00")));
    }

    @Test
    void constructor_shouldRejectLateFeePercentageAboveOneHundred() {
        assertThrows(IllegalArgumentException.class,
                () -> createService(90, new BigDecimal("100.01")));
    }

    @Test
    void constructor_shouldRejectZeroLateFeePercentage() {
        assertThrows(IllegalArgumentException.class,
                () -> createService(90, BigDecimal.ZERO));
    }

    private LoanDelinquencyService createService(int reviewDays, BigDecimal feePercentage) {
        return new LoanDelinquencyService(
                loanRepository,
                scheduleRepository,
                latePaymentChargeRepository,
                recoveryActionRepository,
                userRepository,
                auditLogService,
                eventPublisher,
                "Asia/Kolkata",
                reviewDays,
                feePercentage
        );
    }
}
