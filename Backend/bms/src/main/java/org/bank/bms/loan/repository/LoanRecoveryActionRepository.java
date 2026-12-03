package org.bank.bms.loan.repository;

import org.bank.bms.loan.entity.LoanRecoveryAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LoanRecoveryActionRepository
        extends JpaRepository<LoanRecoveryAction, UUID> {

    List<LoanRecoveryAction> findByLoanIdOrderByCreatedAtDesc(UUID loanId);
}
