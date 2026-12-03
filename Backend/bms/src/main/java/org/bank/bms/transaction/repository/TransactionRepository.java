
package org.bank.bms.transaction.repository;

import jakarta.persistence.LockModeType;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository
        extends JpaRepository<Transaction, UUID> {

    @Query("""
            SELECT t
            FROM Transaction t
            WHERE t.fromAccount.id IN :accountIds
               OR t.toAccount.id IN :accountIds
            """)
    Page<Transaction> findTransactionsByAccountIds(
            @Param("accountIds") List<UUID> accountIds,
            Pageable pageable
    );

    @Query("""
            SELECT t
            FROM Transaction t
            WHERE t.fromAccount.accountNumber = :accountNumber
               OR t.toAccount.accountNumber = :accountNumber
            """)
    Page<Transaction> findTransactionsByAccountNumber(
            @Param("accountNumber") String accountNumber,
            Pageable pageable
    );

    // Total volume of all completed transactions.
    @Query("""
            SELECT SUM(t.amount)
            FROM Transaction t
            WHERE t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
            """)
    BigDecimal sumTotalTransactionVolume();

    // Count transactions by their status.
    long countByStatus(TransactionStatus status);

    // Total volume of completed transactions within a date range.
    @Query("""
            SELECT SUM(t.amount)
            FROM Transaction t
            WHERE t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
              AND t.createdAt >= :startDate
              AND t.createdAt < :endDate
            """)
    BigDecimal sumMonthlyTransactionVolume(
            @Param("startDate") OffsetDateTime startDate,
            @Param("endDate") OffsetDateTime endDate
    );

    // Total completed deposits.
    @Query("""
            SELECT SUM(t.amount)
            FROM Transaction t
            WHERE t.transactionType =
                org.bank.bms.transaction.entity.TransactionType.DEPOSIT
              AND t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
            """)
    BigDecimal sumTotalDepositAmount();

    // Total completed withdrawals.
    @Query("""
            SELECT SUM(t.amount)
            FROM Transaction t
            WHERE t.transactionType =
                org.bank.bms.transaction.entity.TransactionType.WITHDRAWAL
              AND t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
            """)
    BigDecimal sumTotalWithdrawalAmount();

    // Total completed transfers.
    @Query("""
            SELECT SUM(t.amount)
            FROM Transaction t
            WHERE t.transactionType =
                org.bank.bms.transaction.entity.TransactionType.TRANSFER
              AND t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
            """)
    BigDecimal sumTotalTransferAmount();

    /**
     * Account closure must not proceed while a transaction touching the account
     * is pending (including fraud-held transactions). A rejected fraud hold
     * remains classified as HOLD but has FAILED transaction status and is resolved.
     */
    @Query("""
            SELECT CASE WHEN COUNT(t) > 0 THEN true ELSE false END
            FROM Transaction t
            LEFT JOIN t.fromAccount sourceAccount
            LEFT JOIN t.toAccount destinationAccount
            WHERE (sourceAccount.id = :accountId OR destinationAccount.id = :accountId)
              AND t.status =
                    org.bank.bms.transaction.entity.TransactionStatus.PENDING
            """)
    boolean existsUnresolvedTransactionForAccount(@Param("accountId") UUID accountId);

    // Fraud velocity counts only successfully completed transactions.
    // Failed/blocked attempts and unresolved holds must not inflate later scores.
    @Query("""
            SELECT COUNT(t)
            FROM Transaction t
            WHERE (t.fromAccount.id = :accountId
                   OR t.toAccount.id = :accountId)
              AND t.status =
                    org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
              AND t.completedAt >= :since
            """)
    long countRecentTransactionsByAccountId(
            @Param("accountId") UUID accountId,
            @Param("since") OffsetDateTime since
    );

    // AML: Total completed customer activity, excluding loan transactions.
    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM Transaction t
            LEFT JOIN t.fromAccount fa
            LEFT JOIN t.toAccount ta
            WHERE t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
              AND t.transactionType IN (
                    org.bank.bms.transaction.entity.TransactionType.DEPOSIT,
                    org.bank.bms.transaction.entity.TransactionType.WITHDRAWAL,
                    org.bank.bms.transaction.entity.TransactionType.TRANSFER
              )
              AND t.completedAt >= :since
              AND t.completedAt <= :until
              AND (
                    fa.customer.id = :customerId
                    OR ta.customer.id = :customerId
              )
            """)
    BigDecimal sumCompletedActivityByCustomerSince(
            @Param("customerId") UUID customerId,
            @Param("since") OffsetDateTime since,
            @Param("until") OffsetDateTime until
    );

    // AML: Count completed customer transactions, excluding loan transactions.
    @Query("""
            SELECT COUNT(t)
            FROM Transaction t
            LEFT JOIN t.fromAccount fa
            LEFT JOIN t.toAccount ta
            WHERE t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
              AND t.transactionType IN (
                    org.bank.bms.transaction.entity.TransactionType.DEPOSIT,
                    org.bank.bms.transaction.entity.TransactionType.WITHDRAWAL,
                    org.bank.bms.transaction.entity.TransactionType.TRANSFER
              )
              AND t.completedAt >= :since
              AND t.completedAt <= :until
              AND (
                    fa.customer.id = :customerId
                    OR ta.customer.id = :customerId
              )
            """)
    long countCompletedActivityByCustomerSince(
            @Param("customerId") UUID customerId,
            @Param("since") OffsetDateTime since,
            @Param("until") OffsetDateTime until
    );

    // AML: Total completed incoming activity, excluding loan transactions.
    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM Transaction t
            JOIN t.toAccount ta
            WHERE ta.customer.id = :customerId
              AND t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
              AND t.transactionType IN (
                    org.bank.bms.transaction.entity.TransactionType.DEPOSIT,
                    org.bank.bms.transaction.entity.TransactionType.TRANSFER
              )
              AND t.completedAt >= :since
              AND t.completedAt <= :until
            """)
    BigDecimal sumCompletedIncomingByCustomerSince(
            @Param("customerId") UUID customerId,
            @Param("since") OffsetDateTime since,
            @Param("until") OffsetDateTime until
    );

    // AML: Total completed outgoing activity, excluding loan transactions.
    @Query("""
            SELECT COALESCE(SUM(t.amount), 0)
            FROM Transaction t
            JOIN t.fromAccount fa
            WHERE fa.customer.id = :customerId
              AND t.status =
                org.bank.bms.transaction.entity.TransactionStatus.COMPLETED
              AND t.transactionType IN (
                    org.bank.bms.transaction.entity.TransactionType.WITHDRAWAL,
                    org.bank.bms.transaction.entity.TransactionType.TRANSFER
              )
              AND t.completedAt >= :since
              AND t.completedAt <= :until
            """)
    BigDecimal sumCompletedOutgoingByCustomerSince(
            @Param("customerId") UUID customerId,
            @Param("since") OffsetDateTime since,
            @Param("until") OffsetDateTime until
    );

    /**
     * Read-only fraud register. By default it returns REVIEW, HOLD and BLOCK
     * classifications; callers may narrow it with optional filters. PASS records
     * are intentionally excluded from the fraud register unless explicitly asked.
     */
    @Query(
            value = """
                    SELECT t
                    FROM Transaction t
                    LEFT JOIN t.fromAccount sourceAccount
                    LEFT JOIN t.toAccount destinationAccount
                    WHERE (
                        (:fraudStatus IS NOT NULL AND t.fraudStatus = :fraudStatus)
                        OR (:fraudStatus IS NULL AND t.fraudStatus IN (
                            org.bank.bms.fraud.entity.FraudStatus.REVIEW,
                            org.bank.bms.fraud.entity.FraudStatus.HOLD,
                            org.bank.bms.fraud.entity.FraudStatus.BLOCK
                        ))
                    )
                      AND (:transactionStatus IS NULL OR t.status = :transactionStatus)
                      AND (:transactionType IS NULL OR t.transactionType = :transactionType)
                      AND (:minScore IS NULL OR t.fraudScore >= :minScore)
                      AND (:maxScore IS NULL OR t.fraudScore <= :maxScore)
                      AND (:minAmount IS NULL OR t.amount >= :minAmount)
                      AND (:maxAmount IS NULL OR t.amount <= :maxAmount)
                      AND t.createdAt >= COALESCE(:fromDate, t.createdAt)
                      AND t.createdAt <= COALESCE(:toDate, t.createdAt)
                      AND (
                          LOWER(COALESCE(sourceAccount.accountNumber, '')) LIKE CONCAT('%', LOWER(:search), '%')
                          OR LOWER(COALESCE(destinationAccount.accountNumber, '')) LIKE CONCAT('%', LOWER(:search), '%')
                          OR LOWER(CAST(t.id AS string)) LIKE CONCAT('%', LOWER(:search), '%')
                      )
                    """,
            countQuery = """
                    SELECT COUNT(t)
                    FROM Transaction t
                    LEFT JOIN t.fromAccount sourceAccount
                    LEFT JOIN t.toAccount destinationAccount
                    WHERE (
                        (:fraudStatus IS NOT NULL AND t.fraudStatus = :fraudStatus)
                        OR (:fraudStatus IS NULL AND t.fraudStatus IN (
                            org.bank.bms.fraud.entity.FraudStatus.REVIEW,
                            org.bank.bms.fraud.entity.FraudStatus.HOLD,
                            org.bank.bms.fraud.entity.FraudStatus.BLOCK
                        ))
                    )
                      AND (:transactionStatus IS NULL OR t.status = :transactionStatus)
                      AND (:transactionType IS NULL OR t.transactionType = :transactionType)
                      AND (:minScore IS NULL OR t.fraudScore >= :minScore)
                      AND (:maxScore IS NULL OR t.fraudScore <= :maxScore)
                      AND (:minAmount IS NULL OR t.amount >= :minAmount)
                      AND (:maxAmount IS NULL OR t.amount <= :maxAmount)
                      AND t.createdAt >= COALESCE(:fromDate, t.createdAt)
                      AND t.createdAt <= COALESCE(:toDate, t.createdAt)
                      AND (
                          LOWER(COALESCE(sourceAccount.accountNumber, '')) LIKE CONCAT('%', LOWER(:search), '%')
                          OR LOWER(COALESCE(destinationAccount.accountNumber, '')) LIKE CONCAT('%', LOWER(:search), '%')
                          OR LOWER(CAST(t.id AS string)) LIKE CONCAT('%', LOWER(:search), '%')
                      )
                    """
    )
    Page<Transaction> searchFraudRegister(
            @Param("fraudStatus") FraudStatus fraudStatus,
            @Param("transactionStatus") TransactionStatus transactionStatus,
            @Param("transactionType") TransactionType transactionType,
            @Param("minScore") Integer minScore,
            @Param("maxScore") Integer maxScore,
            @Param("minAmount") BigDecimal minAmount,
            @Param("maxAmount") BigDecimal maxAmount,
            @Param("fromDate") OffsetDateTime fromDate,
            @Param("toDate") OffsetDateTime toDate,
            @Param("search") String search,
            Pageable pageable
    );

    Page<Transaction> findByFraudStatus(
            FraudStatus fraudStatus,
            Pageable pageable
    );

    /**
     * Loads only the source-account ownership chain required for a fraud
     * investigation. Contact details are fetched on demand, never in the
     * paginated fraud queue.
     */
    @EntityGraph(attributePaths = {
            "fromAccount",
            "fromAccount.customer",
            "fromAccount.customer.user"
    })
    @Query("""
            SELECT t
            FROM Transaction t
            WHERE t.id = :transactionId
            """)
    Optional<Transaction> findForFraudInvestigation(
            @Param("transactionId") UUID transactionId
    );

    // Lock a transaction while a staff member approves or rejects it.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t
            FROM Transaction t
            WHERE t.id = :transactionId
            """)
    Optional<Transaction> findByIdForUpdate(
            @Param("transactionId") UUID transactionId
    );

    Page<Transaction> findByFraudStatusAndStatus(
            FraudStatus fraudStatus,
            TransactionStatus status,
            Pageable pageable
    );


    // Analytics: Monthly completed transaction volume for the requested period.
    @Query(value = """
            SELECT
                TO_CHAR(DATE_TRUNC('month', created_at), 'YYYY-MM') AS month,
                COALESCE(SUM(amount), 0) AS volume,
                COUNT(*) AS transaction_count
            FROM transactions
            WHERE status = 'COMPLETED'
              AND created_at >= :startDate
              AND created_at < :endDate
            GROUP BY DATE_TRUNC('month', created_at)
            ORDER BY DATE_TRUNC('month', created_at)
            """, nativeQuery = true)
    List<Object[]> findMonthlyTransactionAnalytics(
            @Param("startDate") OffsetDateTime startDate,
            @Param("endDate") OffsetDateTime endDate
    );




    /**
     * Full transaction history relevant to an AML customer investigation.
     * Includes completed, pending and failed activity so investigators can
     * distinguish executed transactions from attempted or blocked activity.
     */
    @Query("""
            SELECT DISTINCT t
            FROM Transaction t
            LEFT JOIN t.fromAccount sourceAccount
            LEFT JOIN t.toAccount destinationAccount
            WHERE sourceAccount.customer.id = :customerId
               OR destinationAccount.customer.id = :customerId
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findCustomerTransactionHistory(
            @Param("customerId") UUID customerId,
            Pageable pageable
    );

}
