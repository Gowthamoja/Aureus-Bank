package org.bank.bms.loan.service;

import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanRepaymentSchedule;
import org.bank.bms.loan.repository.LoanRepaymentScheduleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanRepaymentScheduleServiceTest {

    @Mock
    private LoanRepaymentScheduleRepository scheduleRepository;

    private LoanRepaymentScheduleService service;

    @BeforeEach
    void setUp() {
        service = new LoanRepaymentScheduleService(scheduleRepository);
    }

    @Test
    void generateSchedule_shouldCreateOneInstallmentPerTenureMonth() {
        UUID loanId = UUID.randomUUID();
        Loan loan = createLoan(loanId);
        when(scheduleRepository.findByLoanIdOrderByEmiNumberAsc(loanId))
                .thenReturn(List.of());

        service.generateSchedule(loan);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LoanRepaymentSchedule>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(scheduleRepository).saveAll(captor.capture());

        List<LoanRepaymentSchedule> schedules = captor.getValue();
        assertEquals(3, schedules.size());
        assertEquals(1, schedules.get(0).getEmiNumber());
        assertEquals(2, schedules.get(1).getEmiNumber());
        assertEquals(3, schedules.get(2).getEmiNumber());
        assertEquals("2026-02-15", schedules.get(0).getDueDate().toString());
        assertEquals("2026-03-15", schedules.get(1).getDueDate().toString());
        assertEquals("2026-04-15", schedules.get(2).getDueDate().toString());

        BigDecimal totalPrincipal = schedules.stream()
                .map(LoanRepaymentSchedule::getPrincipalDue)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertEquals(0, new BigDecimal("30000.00").compareTo(totalPrincipal));
    }

    @Test
    void generateSchedule_shouldUseIndiaLocalDateWhenDisbursementTimestampIsUtc() {
        UUID loanId = UUID.randomUUID();
        Loan loan = createLoan(loanId);
        loan.setDisbursedAt(OffsetDateTime.of(
                2026, 1, 15, 20, 0, 0, 0, ZoneOffset.UTC
        ));
        when(scheduleRepository.findByLoanIdOrderByEmiNumberAsc(loanId))
                .thenReturn(List.of());

        service.generateSchedule(loan);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<LoanRepaymentSchedule>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(scheduleRepository).saveAll(captor.capture());

        assertEquals("2026-02-16", captor.getValue().get(0).getDueDate().toString());
    }

    @Test
    void generateSchedule_shouldRejectDuplicateScheduleGeneration() {
        UUID loanId = UUID.randomUUID();
        Loan loan = createLoan(loanId);
        when(scheduleRepository.findByLoanIdOrderByEmiNumberAsc(loanId))
                .thenReturn(List.of(new LoanRepaymentSchedule()));

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> service.generateSchedule(loan)
        );

        assertEquals("Repayment schedule already exists for this loan", exception.getMessage());
        verify(scheduleRepository, never()).saveAll(any());
    }


    @Test
    void getSchedule_shouldMapRepositoryRowsToResponseDtos() {
        UUID loanId = UUID.randomUUID();
        Loan loan = createLoan(loanId);
        LoanRepaymentSchedule schedule = new LoanRepaymentSchedule();
        schedule.setId(UUID.randomUUID());
        schedule.setLoan(loan);
        schedule.setEmiNumber(1);
        schedule.setDueDate(java.time.LocalDate.of(2026, 2, 15));
        schedule.setScheduledEmi(new BigDecimal("10300.00"));
        schedule.setPrincipalDue(new BigDecimal("10000.00"));
        schedule.setInterestDue(new BigDecimal("300.00"));
        schedule.setStatus(org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING);
        when(scheduleRepository.findByLoanIdOrderByEmiNumberAsc(loanId))
                .thenReturn(List.of(schedule));

        var result = service.getSchedule(loanId);

        assertEquals(1, result.size());
        assertEquals(schedule.getId(), result.get(0).scheduleId());
        assertEquals(loanId, result.get(0).loanId());
        assertEquals(1, result.get(0).emiNumber());
        assertEquals(new BigDecimal("10300.00"), result.get(0).scheduledEmi());
        assertEquals(org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING,
                result.get(0).status());
    }

    private Loan createLoan(UUID loanId) {
        Loan loan = new Loan();
        loan.setId(loanId);
        loan.setApprovedAmount(new BigDecimal("30000.00"));
        loan.setAnnualInterestRate(new BigDecimal("12.00"));
        loan.setTenureMonths(3);
        loan.setEmiAmount(new BigDecimal("10300.00"));
        loan.setDisbursedAt(OffsetDateTime.of(2026, 1, 15, 10, 0, 0, 0, ZoneOffset.UTC));
        return loan;
    }
}
