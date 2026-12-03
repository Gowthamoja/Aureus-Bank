
package org.bank.bms.loan.repository;

import org.bank.bms.loan.entity.Loan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LoanRepository extends JpaRepository<Loan, UUID>, JpaSpecificationExecutor<Loan> {

    @EntityGraph(attributePaths = {"customer", "customer.user", "disbursementAccount"})
    @Query("SELECT l FROM Loan l WHERE l.id = :id")
    Optional<Loan> findStaffApplicationById(@Param("id") UUID id);

    @Override
    @EntityGraph(attributePaths = {"customer", "customer.user", "disbursementAccount"})
    Page<Loan> findAll(Specification<Loan> specification, Pageable pageable);


    List<Loan> findByCustomerId(UUID customerId);

    List<Loan> findByCustomerIdOrderByAppliedAtDesc(UUID customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Loan l WHERE l.id = :loanId")
    Optional<Loan> findByIdForUpdate(@Param("loanId") UUID loanId);

    /**
     * Returns loans with at least one unpaid installment whose due date has passed.
     * This unfiltered query intentionally has no nullable search parameter. PostgreSQL
     * cannot always infer the type of a null parameter used in an ":search IS NULL"
     * predicate when Hibernate generates the query.
     */
    @EntityGraph(attributePaths = {"customer", "customer.user"})
    @Query(value = """
            SELECT l
            FROM Loan l
            WHERE l.status IN (
                org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                org.bank.bms.loan.entity.LoanStatus.DEFAULTED
            )
            AND EXISTS (
                SELECT s.id
                FROM LoanRepaymentSchedule s
                WHERE s.loan = l
                  AND s.dueDate < :today
                  AND s.status IN (
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING,
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.OVERDUE
                  )
            )
            """,
            countQuery = """
            SELECT COUNT(l)
            FROM Loan l
            WHERE l.status IN (
                org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                org.bank.bms.loan.entity.LoanStatus.DEFAULTED
            )
            AND EXISTS (
                SELECT s.id
                FROM LoanRepaymentSchedule s
                WHERE s.loan = l
                  AND s.dueDate < :today
                  AND s.status IN (
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING,
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.OVERDUE
                  )
            )
            """)
    Page<Loan> findLoansWithOverdueSchedules(
            @Param("today") LocalDate today,
            Pageable pageable
    );

    /**
     * Search variant for the delinquency queue. The search parameter is always
     * non-null; callers must use the unfiltered query when no search is supplied.
     */
    @EntityGraph(attributePaths = {"customer", "customer.user"})
    @Query(value = """
            SELECT l
            FROM Loan l
            WHERE l.status IN (
                org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                org.bank.bms.loan.entity.LoanStatus.DEFAULTED
            )
            AND EXISTS (
                SELECT s.id
                FROM LoanRepaymentSchedule s
                WHERE s.loan = l
                  AND s.dueDate < :today
                  AND s.status IN (
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING,
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.OVERDUE
                  )
            )
            AND (
                LOWER(l.customer.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(l.customer.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(l.customer.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
            )
            """,
            countQuery = """
            SELECT COUNT(l)
            FROM Loan l
            WHERE l.status IN (
                org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                org.bank.bms.loan.entity.LoanStatus.DEFAULTED
            )
            AND EXISTS (
                SELECT s.id
                FROM LoanRepaymentSchedule s
                WHERE s.loan = l
                  AND s.dueDate < :today
                  AND s.status IN (
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.PENDING,
                      org.bank.bms.loan.entity.RepaymentScheduleStatus.OVERDUE
                  )
            )
            AND (
                LOWER(l.customer.firstName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(l.customer.lastName) LIKE LOWER(CONCAT('%', :search, '%'))
                OR LOWER(l.customer.user.email) LIKE LOWER(CONCAT('%', :search, '%'))
            )
            """)
    Page<Loan> searchLoansWithOverdueSchedules(
            @Param("search") String search,
            @Param("today") LocalDate today,
            Pageable pageable
    );

    // Sum of all historically disbursed loan amounts.
    @Query("""
            SELECT SUM(l.approvedAmount)
            FROM Loan l
            WHERE l.status IN (
                org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                org.bank.bms.loan.entity.LoanStatus.DEFAULTED,
                org.bank.bms.loan.entity.LoanStatus.CLOSED
            )
            """)
    BigDecimal sumTotalDisbursedLoanAmount();

    // Sum of remaining unpaid principal for loans still being repaid.
    @Query("""
            SELECT SUM(l.outstandingAmount)
            FROM Loan l
            WHERE l.status IN (
                org.bank.bms.loan.entity.LoanStatus.DISBURSED,
                org.bank.bms.loan.entity.LoanStatus.ACTIVE,
                org.bank.bms.loan.entity.LoanStatus.DEFAULTED
            )
            """)
    BigDecimal sumTotalOutstandingLoanPrincipal();
}
