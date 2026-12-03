package org.bank.bms.loan.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanRepayment;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LoanRepaymentRepositoryTest {
    @Autowired LoanRepaymentRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    void shouldSaveAndFindRepaymentsForLoanNewestFirst() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.ACTIVE);
        Transaction transaction = new Transaction();
        transaction.setTransactionType(TransactionType.LOAN_REPAYMENT);
        transaction.setAmount(new BigDecimal("3550.00"));
        transaction.setStatus(TransactionStatus.COMPLETED);
        entityManager.persist(transaction);

        LoanRepayment repayment = new LoanRepayment();
        repayment.setLoan(loan);
        repayment.setTransaction(transaction);
        repayment.setAmount(new BigDecimal("3550.00"));
        repayment.setPrincipalPaid(new BigDecimal("3000.00"));
        repayment.setInterestPaid(new BigDecimal("550.00"));
        repayment.setLateFeePaid(BigDecimal.ZERO);
        repayment.setOutstandingBalance(new BigDecimal("27000.00"));
        repayment.setRepaymentDate(OffsetDateTime.now());
        entityManager.persist(repayment);
        entityManager.flush();

        var results = repository.findByLoanIdOrderByRepaymentDateDesc(loan.getId());
        assertEquals(1, results.size());
        assertEquals(new BigDecimal("3550.00"), results.get(0).getAmount());
        assertEquals(new BigDecimal("3000.00"), results.get(0).getPrincipalPaid());
    }
}
