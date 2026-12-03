package org.bank.bms.compliance.repository;

import jakarta.persistence.LockModeType;
import org.bank.bms.compliance.dto.AmlInvestigationCaseSummaryDto;
import org.bank.bms.compliance.entity.AmlCaseStatus;
import org.bank.bms.compliance.entity.AmlInvestigationCase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface AmlInvestigationCaseRepository
        extends JpaRepository<AmlInvestigationCase, UUID> {

    @Query(
            value = """
                SELECT new org.bank.bms.compliance.dto.AmlInvestigationCaseSummaryDto(
                    c.id,
                    c.caseReference,
                    customer.id,
                    concat(customer.firstName, ' ', customer.lastName),
                    customer.user.email,
                    c.status,
                    c.priority,
                    assignee.id,
                    assignee.email,
                    count(distinct alert.id),
                    c.createdAt,
                    c.updatedAt
                )
                FROM AmlInvestigationCase c
                JOIN c.customer customer
                LEFT JOIN c.assignedTo assignee
                LEFT JOIN c.alerts alert
                WHERE (:status IS NULL OR c.status = :status)
                  AND (
                      lower(c.caseReference) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.firstName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.lastName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.user.email) LIKE lower(concat('%', :search, '%'))
                  )
                GROUP BY
                    c.id,
                    c.caseReference,
                    customer.id,
                    customer.firstName,
                    customer.lastName,
                    customer.user.email,
                    c.status,
                    c.priority,
                    assignee.id,
                    assignee.email,
                    c.createdAt,
                    c.updatedAt
                ORDER BY c.updatedAt DESC
                """,
            countQuery = """
                SELECT count(c.id)
                FROM AmlInvestigationCase c
                JOIN c.customer customer
                WHERE (:status IS NULL OR c.status = :status)
                  AND (
                      lower(c.caseReference) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.firstName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.lastName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.user.email) LIKE lower(concat('%', :search, '%'))
                  )
                """
    )
    Page<AmlInvestigationCaseSummaryDto> findCaseSummaries(
            @Param("status") AmlCaseStatus status,
            @Param("search") String search,
            Pageable pageable
    );

    @Query(
            value = """
                SELECT new org.bank.bms.compliance.dto.AmlInvestigationCaseSummaryDto(
                    c.id,
                    c.caseReference,
                    customer.id,
                    concat(customer.firstName, ' ', customer.lastName),
                    customer.user.email,
                    c.status,
                    c.priority,
                    assignee.id,
                    assignee.email,
                    count(distinct alert.id),
                    c.createdAt,
                    c.updatedAt
                )
                FROM AmlInvestigationCase c
                JOIN c.customer customer
                LEFT JOIN c.assignedTo assignee
                LEFT JOIN c.alerts alert
                WHERE (:status IS NULL OR c.status = :status)
                  AND EXISTS (
                      SELECT activity.id
                      FROM AmlCaseActivity activity
                      WHERE activity.investigationCase = c
                        AND activity.actor.id = :actorId
                        AND activity.activityType = org.bank.bms.compliance.entity.AmlCaseActivityType.ESCALATED
                  )
                  AND (
                      lower(c.caseReference) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.firstName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.lastName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.user.email) LIKE lower(concat('%', :search, '%'))
                  )
                GROUP BY
                    c.id, c.caseReference, customer.id, customer.firstName,
                    customer.lastName, customer.user.email, c.status, c.priority,
                    assignee.id, assignee.email, c.createdAt, c.updatedAt
                ORDER BY c.updatedAt DESC
                """,
            countQuery = """
                SELECT count(c.id)
                FROM AmlInvestigationCase c
                JOIN c.customer customer
                WHERE (:status IS NULL OR c.status = :status)
                  AND EXISTS (
                      SELECT activity.id
                      FROM AmlCaseActivity activity
                      WHERE activity.investigationCase = c
                        AND activity.actor.id = :actorId
                        AND activity.activityType = org.bank.bms.compliance.entity.AmlCaseActivityType.ESCALATED
                  )
                  AND (
                      lower(c.caseReference) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.firstName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.lastName) LIKE lower(concat('%', :search, '%'))
                      OR lower(customer.user.email) LIKE lower(concat('%', :search, '%'))
                  )
                """
    )
    Page<AmlInvestigationCaseSummaryDto> findCaseSummariesEscalatedByActor(
            @Param("status") AmlCaseStatus status,
            @Param("search") String search,
            @Param("actorId") UUID actorId,
            Pageable pageable
    );

    Page<AmlInvestigationCase>
    findByPrincipalOfficerReview_PrincipalOfficer_IdOrderByUpdatedAtDesc(
            UUID principalOfficerId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {
            "customer",
            "customer.user",
            "assignedTo",
            "openedBy",
            "alerts",
            "principalOfficerReview"
    })
    @Query("""
            SELECT DISTINCT c
            FROM AmlInvestigationCase c
            WHERE c.id = :caseId
            """)
    Optional<AmlInvestigationCase> findDetailedById(
            @Param("caseId") UUID caseId
    );

    Optional<AmlInvestigationCase>
    findFirstByCustomer_IdAndStatusInOrderByCreatedAtDesc(
            UUID customerId,
            Collection<AmlCaseStatus> statuses
    );

    boolean existsByCustomer_IdAndStatusIn(
            UUID customerId,
            Collection<AmlCaseStatus> statuses
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT c
            FROM AmlInvestigationCase c
            WHERE c.id = :caseId
            """)
    Optional<AmlInvestigationCase> findByIdForUpdate(
            @Param("caseId") UUID caseId
    );

    Page<AmlInvestigationCase> findByStatusOrderByUpdatedAtDesc(
            AmlCaseStatus status,
            Pageable pageable
    );


}
