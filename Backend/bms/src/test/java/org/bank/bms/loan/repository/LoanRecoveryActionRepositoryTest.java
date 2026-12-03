package org.bank.bms.loan.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanRecoveryAction;
import org.bank.bms.loan.entity.LoanRecoveryActionType;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LoanRecoveryActionRepositoryTest {
    @Autowired LoanRecoveryActionRepository repository;
    @Autowired EntityManager entityManager;

    @Test
    void shouldSaveAndFindRecoveryActionsForLoan() {
        Loan loan = LoanRepositoryTestData.persistLoan(entityManager, LoanStatus.DEFAULTED);
        User actor = loan.getCustomer().getUser();
        LoanRecoveryAction action = new LoanRecoveryAction();
        action.setLoan(loan);
        action.setActor(actor);
        action.setActionType(LoanRecoveryActionType.CONTACT_ATTEMPT);
        action.setNotes("Called customer to discuss overdue EMI");
        entityManager.persist(action);
        entityManager.flush();

        var results = repository.findByLoanIdOrderByCreatedAtDesc(loan.getId());
        assertEquals(1, results.size());
        assertEquals(LoanRecoveryActionType.CONTACT_ATTEMPT, results.get(0).getActionType());
        assertEquals("Called customer to discuss overdue EMI", results.get(0).getNotes());
    }
}
