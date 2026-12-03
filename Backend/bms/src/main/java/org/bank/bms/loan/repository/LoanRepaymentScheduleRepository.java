
package org.bank.bms.loan.repository;

import org.bank.bms.loan.entity.LoanRepaymentSchedule;
import org.bank.bms.loan.entity.RepaymentScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface LoanRepaymentScheduleRepository
        extends JpaRepository<LoanRepaymentSchedule, UUID> {

    List<LoanRepaymentSchedule> findByLoanIdOrderByEmiNumberAsc(UUID loanId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s
            FROM LoanRepaymentSchedule s
            WHERE s.loan.id = :loanId
            ORDER BY s.emiNumber ASC
            """)
    List<LoanRepaymentSchedule> findByLoanIdOrderByEmiNumberAscForUpdate(
            @Param("loanId") UUID loanId
    );

    List<LoanRepaymentSchedule> findByLoanIdAndStatusOrderByEmiNumberAsc(
            UUID loanId,
            RepaymentScheduleStatus status
    );

    List<LoanRepaymentSchedule> findByLoanIdAndStatusOrderByDueDateAsc(
            UUID loanId,
            RepaymentScheduleStatus status
    );

    List<LoanRepaymentSchedule> findByLoanIdInAndStatusOrderByDueDateAsc(
            Collection<UUID> loanIds,
            RepaymentScheduleStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s
            FROM LoanRepaymentSchedule s
            JOIN s.loan l
            WHERE s.status = org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING
              AND s.dueDate < :today
              AND l.status IN (
                  org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                  org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                  org.bank.bms.loan.entity.LoanStatus.DEFAULTED
              )
            ORDER BY s.dueDate ASC
            """)
    List<LoanRepaymentSchedule> findPendingSchedulesDueBeforeForUpdate(
            @Param("today") LocalDate today
    );

    @Query("""
            SELECT s
            FROM LoanRepaymentSchedule s
            WHERE s.loan.id = :loanId
              AND s.dueDate < :today
              AND s.status IN (
                  org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING,
                  org.bank.bms.loan.entity.RepaymentScheduleStatus.OVERDUE
              )
            ORDER BY s.dueDate ASC
            """)
    List<LoanRepaymentSchedule> findUnpaidSchedulesDueBefore(
            @Param("loanId") UUID loanId,
            @Param("today") LocalDate today
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s
            FROM LoanRepaymentSchedule s
            WHERE s.status = org.bank.bms.loan.entity.RepaymentScheduleStatus.OVERDUE
              AND NOT EXISTS (
                  SELECT c.id
                  FROM LoanLatePaymentCharge c
                  WHERE c.repaymentSchedule = s
              )
            ORDER BY s.loan.id ASC, s.emiNumber ASC
            """)
    List<LoanRepaymentSchedule> findOverdueSchedulesWithoutLateCharge();
}
