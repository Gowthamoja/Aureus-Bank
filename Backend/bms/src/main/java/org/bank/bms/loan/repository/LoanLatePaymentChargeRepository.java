package org.bank.bms.loan.repository;

import org.bank.bms.loan.entity.LatePaymentChargeStatus;
import org.bank.bms.loan.entity.LoanLatePaymentCharge;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LoanLatePaymentChargeRepository
        extends JpaRepository<LoanLatePaymentCharge, UUID> {

    Optional<LoanLatePaymentCharge> findByRepaymentScheduleId(UUID scheduleId);

    List<LoanLatePaymentCharge> findByLoanIdOrderByAssessedAtDesc(UUID loanId);

    List<LoanLatePaymentCharge> findByLoanIdAndStatusOrderByAssessedAtAsc(
            UUID loanId,
            LatePaymentChargeStatus status
    );
}
