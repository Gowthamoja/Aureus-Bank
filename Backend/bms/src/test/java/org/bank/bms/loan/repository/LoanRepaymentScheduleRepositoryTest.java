package org.bank.bms.loan.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanRepaymentSchedule;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.RepaymentScheduleStatus;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LoanRepaymentScheduleRepositoryTest {
    @Autowired LoanRepaymentScheduleRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    void shouldFindSchedulesByLoanOrderedByEmiNumber() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        LoanRepaymentSchedule second = schedule(loan, 2, LocalDate.now().plusMonths(2));
        LoanRepaymentSchedule first = schedule(loan, 1, LocalDate.now().plusMonths(1));
        entityManager.persist(second);
        entityManager.persist(first);
        entityManager.flush();

        var results = repository.findByLoanIdOrderByEmiNumberAsc(loan.getId());
        assertEquals(2, results.size());
        assertEquals(1, results.get(0).getEmiNumber());
        assertEquals(2, results.get(1).getEmiNumber());
    }

    @Test
    void shouldFindSchedulesByStatusAndDueDate() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        entityManager.persist(schedule(loan, 1, LocalDate.now().minusDays(2)));
        LoanRepaymentSchedule pending = schedule(loan, 2, LocalDate.now().plusDays(2));
        pending.setStatus(RepaymentScheduleStatus.PENDING);
        entityManager.persist(pending);
        entityManager.flush();

        var overdue = repository.findByLoanIdAndStatusOrderByDueDateAsc(
                loan.getId(), RepaymentScheduleStatus.OVERDUE);
        assertEquals(1, overdue.size());
        assertEquals(1, overdue.get(0).getEmiNumber());
    }

    private LoanRepaymentSchedule schedule(Loan loan, int number, LocalDate dueDate) {
        LoanRepaymentSchedule schedule = new LoanRepaymentSchedule();
        schedule.setLoan(loan);
        schedule.setEmiNumber(number);
        schedule.setDueDate(dueDate);
        schedule.setScheduledEmi(new BigDecimal("3550.00"));
        schedule.setPrincipalDue(new BigDecimal("3000.00"));
        schedule.setInterestDue(new BigDecimal("550.00"));
        schedule.setStatus(RepaymentScheduleStatus.OVERDUE);
        return schedule;
    }
}
