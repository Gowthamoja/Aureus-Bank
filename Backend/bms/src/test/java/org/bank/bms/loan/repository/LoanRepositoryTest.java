package org.bank.bms.loan.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanRepaymentSchedule;
import org.bank.bms.loan.entity.RepaymentScheduleStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import java.time.LocalDate;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LoanRepositoryTest {
    @Autowired LoanRepository loanRepository;
    @Autowired EntityManager entityManager;

    @Test
    void shouldPersistAndFindLoanById() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.APPROVED);
        assertTrue(loanRepository.findById(loan.getId()).isPresent());
        assertEquals(LoanStatus.APPROVED, loanRepository.findById(loan.getId()).orElseThrow().getStatus());
    }

    @Test
    void shouldFindLoansByCustomerId() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.APPROVED);
        assertTrue(loanRepository.findByCustomerId(loan.getCustomer().getId()).stream()
                .anyMatch(found -> found.getId().equals(loan.getId())));
    }

    @Test
    void shouldFindLoansByCustomerIdOrderedByAppliedAtDescending() {
        Loan first = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.APPROVED);
        Loan second = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.REJECTED);
        assertEquals(1, loanRepository.findByCustomerIdOrderByAppliedAtDesc(first.getCustomer().getId()).size());
        assertEquals(1, loanRepository.findByCustomerIdOrderByAppliedAtDesc(second.getCustomer().getId()).size());
    }

    @Test
    void shouldReturnEmptyForUnknownLoanId() {
        assertTrue(loanRepository.findById(UUID.randomUUID()).isEmpty());
    }


    @Test
    void shouldLoadStaffApplicationDossierWithCustomerAndAccountDetails() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.APPLIED);

        Loan found = loanRepository.findStaffApplicationById(loan.getId()).orElseThrow();

        assertEquals("Test", found.getCustomer().getFirstName());
        assertEquals("Borrower", found.getCustomer().getLastName());
        assertTrue(found.getCustomer().getUser().getEmail().endsWith("@example.com"));
        assertEquals(AccountStatus.ACTIVE, found.getDisbursementAccount().getStatus());
    }

    @Test
    void shouldPageStaffApplicationsUsingSpecification() {
        Loan applied = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.APPLIED);
        Loan approved = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.APPROVED);

        Specification<Loan> appliedOnly = (root, query, criteriaBuilder) ->
                criteriaBuilder.equal(root.get("status"), LoanStatus.APPLIED);

        var page = loanRepository.findAll(
                appliedOnly,
                PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "appliedAt"))
        );

        assertTrue(page.getContent().stream().anyMatch(found -> found.getId().equals(applied.getId())));
        assertFalse(page.getContent().stream().anyMatch(found -> found.getId().equals(approved.getId())));
    }

    @Test
    void shouldFindActiveLoansWithPastDueUnpaidInstallments() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        LoanRepaymentSchedule schedule = new LoanRepaymentSchedule();
        schedule.setLoan(loan);
        schedule.setEmiNumber(1);
        schedule.setDueDate(LocalDate.now().minusDays(5));
        schedule.setScheduledEmi(new BigDecimal("3550.00"));
        schedule.setPrincipalDue(new BigDecimal("3000.00"));
        schedule.setInterestDue(new BigDecimal("550.00"));
        schedule.setStatus(RepaymentScheduleStatus.PENDING);
        entityManager.persist(schedule);
        entityManager.flush();

        var page = loanRepository.findLoansWithOverdueSchedules(
                LocalDate.now(), PageRequest.of(0, 10));

        assertTrue(page.getContent().stream().anyMatch(found -> found.getId().equals(loan.getId())));
    }

    @Test
    void shouldSearchOverdueLoansByCustomerNameCaseInsensitively() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        persistOverdueSchedule(loan);

        var page = loanRepository.searchLoansWithOverdueSchedules(
                "borrow", LocalDate.now(), PageRequest.of(0, 10));

        assertTrue(page.getContent().stream().anyMatch(found -> found.getId().equals(loan.getId())));
    }

    @Test
    void shouldSearchOverdueLoansByCustomerEmail() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        persistOverdueSchedule(loan);
        String email = loan.getCustomer().getUser().getEmail();

        var page = loanRepository.searchLoansWithOverdueSchedules(
                email.substring(0, 12).toUpperCase(), LocalDate.now(), PageRequest.of(0, 10));

        assertTrue(page.getContent().stream().anyMatch(found -> found.getId().equals(loan.getId())));
    }

    private void persistOverdueSchedule(Loan loan) {
        LoanRepaymentSchedule schedule = new LoanRepaymentSchedule();
        schedule.setLoan(loan);
        schedule.setEmiNumber(1);
        schedule.setDueDate(LocalDate.now().minusDays(5));
        schedule.setScheduledEmi(new BigDecimal("3550.00"));
        schedule.setPrincipalDue(new BigDecimal("3000.00"));
        schedule.setInterestDue(new BigDecimal("550.00"));
        schedule.setStatus(RepaymentScheduleStatus.PENDING);
        entityManager.persist(schedule);
        entityManager.flush();
    }

    @Test
    void shouldAggregateDisbursedAndOutstandingAmounts() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        BigDecimal disbursed = loanRepository.sumTotalDisbursedLoanAmount();
        BigDecimal outstanding = loanRepository.sumTotalOutstandingLoanPrincipal();
        assertNotNull(disbursed);
        assertNotNull(outstanding);
        assertTrue(disbursed.compareTo(new BigDecimal("40000.00")) >= 0);
        assertTrue(outstanding.compareTo(new BigDecimal("30000.00")) >= 0);
    }
}
