package org.bank.bms.account.repository;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    List<Account> findByCustomerId(UUID customerId);

    long countByCustomerId(UUID customerId);

    Optional<Account> findByAccountNumber(String accountNumber);

    boolean existsByAccountNumber(String accountNumber);

    long countByStatus(AccountStatus status);

    @EntityGraph(attributePaths = {"customer", "customer.user"})
    Page<Account> findByStatusOrderByCreatedAtDesc(AccountStatus status, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "customer.user"})
    @Query("SELECT a FROM Account a")
    Page<Account> findAllForStaff(Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "customer.user"})
    @Query(value = """
            SELECT a FROM Account a
            JOIN a.customer c JOIN c.user u
            WHERE a.status = :status AND (
                LOWER(a.accountNumber) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(c.firstName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(c.lastName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(COALESCE(c.phone, '')) LIKE LOWER(CONCAT('%', :query, '%'))
            )
            """,
            countQuery = """
            SELECT COUNT(a) FROM Account a
            JOIN a.customer c JOIN c.user u
            WHERE a.status = :status AND (
                LOWER(a.accountNumber) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(c.firstName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(c.lastName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR
                LOWER(COALESCE(c.phone, '')) LIKE LOWER(CONCAT('%', :query, '%'))
            )
            """)
    Page<Account> searchByStatusForStaff(
            @Param("status") AccountStatus status,
            @Param("query") String query,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"customer", "customer.user"})
    @Query(value = """
            SELECT a FROM Account a
            JOIN a.customer c JOIN c.user u
            WHERE LOWER(a.accountNumber) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(c.firstName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(c.lastName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(COALESCE(c.phone, '')) LIKE LOWER(CONCAT('%', :query, '%'))
            """,
            countQuery = """
            SELECT COUNT(a) FROM Account a
            JOIN a.customer c JOIN c.user u
            WHERE LOWER(a.accountNumber) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(c.firstName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(c.lastName) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(u.email) LIKE LOWER(CONCAT('%', :query, '%')) OR
                  LOWER(COALESCE(c.phone, '')) LIKE LOWER(CONCAT('%', :query, '%'))
            """)
    Page<Account> searchAccountsForStaff(@Param("query") String query, Pageable pageable);

    @EntityGraph(attributePaths = {"customer", "customer.user"})
    @Query("SELECT a FROM Account a WHERE a.id = :accountId")
    Optional<Account> findByIdForStaffDetails(@Param("accountId") UUID accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.accountNumber = :accountNumber")
    Optional<Account> findByAccountNumberForUpdate(@Param("accountNumber") String accountNumber);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM Account a WHERE a.id = :accountId")
    Optional<Account> findByIdForUpdate(@Param("accountId") UUID accountId);
}
