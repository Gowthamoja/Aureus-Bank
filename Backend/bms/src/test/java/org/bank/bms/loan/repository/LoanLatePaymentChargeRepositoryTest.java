package org.bank.bms.loan.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.loan.entity.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LoanLatePaymentChargeRepositoryTest {
    @Autowired LoanLatePaymentChargeRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    void shouldFindChargeByRepaymentScheduleId() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        LoanRepaymentSchedule schedule = new LoanRepaymentSchedule();
        schedule.setLoan(loan);
        schedule.setEmiNumber(1);
        schedule.setDueDate(LocalDate.now().minusDays(5));
        schedule.setScheduledEmi(new BigDecimal("5000.00"));
        schedule.setPrincipalDue(new BigDecimal("4500.00"));
        schedule.setInterestDue(new BigDecimal("500.00"));
        schedule.setStatus(RepaymentScheduleStatus.OVERDUE);
        entityManager.persist(schedule);

        LoanLatePaymentCharge charge = new LoanLatePaymentCharge();
        charge.setLoan(loan);
        charge.setRepaymentSchedule(schedule);
        charge.setChargePercentage(new BigDecimal("2.00"));
        charge.setAmount(new BigDecimal("100.00"));
        charge.setStatus(LatePaymentChargeStatus.OUTSTANDING);
        entityManager.persist(charge);
        entityManager.flush();

        var found = repository.findByRepaymentScheduleId(schedule.getId());
        assertTrue(found.isPresent());
        assertEquals(new BigDecimal("100.00"), found.orElseThrow().getAmount());
    }

    @Test
    void shouldFindChargesForLoanInAssessmentOrder() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        LoanRepaymentSchedule schedule = new LoanRepaymentSchedule();
        schedule.setLoan(loan);
        schedule.setEmiNumber(1);
        schedule.setDueDate(LocalDate.now().minusDays(5));
        schedule.setScheduledEmi(new BigDecimal("5000.00"));
        schedule.setPrincipalDue(new BigDecimal("4500.00"));
        schedule.setInterestDue(new BigDecimal("500.00"));
        schedule.setStatus(RepaymentScheduleStatus.OVERDUE);
        entityManager.persist(schedule);
        LoanLatePaymentCharge charge = new LoanLatePaymentCharge();
        charge.setLoan(loan);
        charge.setRepaymentSchedule(schedule);
        charge.setChargePercentage(new BigDecimal("2.00"));
        charge.setAmount(new BigDecimal("100.00"));
        charge.setStatus(LatePaymentChargeStatus.OUTSTANDING);
        entityManager.persist(charge);
        entityManager.flush();

        assertEquals(1, repository.findByLoanIdAndStatusOrderByAssessedAtAsc(
                loan.getId(), LatePaymentChargeStatus.OUTSTANDING).size());
    }
}
