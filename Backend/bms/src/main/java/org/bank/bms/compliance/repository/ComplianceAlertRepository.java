package org.bank.bms.compliance.repository;

import org.bank.bms.compliance.entity.AmlAlertType;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.entity.PrincipalOfficerDecision;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface ComplianceAlertRepository
        extends JpaRepository<ComplianceAlert, UUID> {

    Page<ComplianceAlert> findAllByOrderByCreatedAtDesc(
            Pageable pageable
    );

    Page<ComplianceAlert> findByStatusOrderByCreatedAtDesc(
            ComplianceAlertStatus status,
            Pageable pageable
    );

    Page<ComplianceAlert> findByCustomer_IdOrderByCreatedAtDesc(
            UUID customerId,
            Pageable pageable
    );

    Page<ComplianceAlert> findByCustomer_IdAndStatusOrderByCreatedAtDesc(
            UUID customerId,
            ComplianceAlertStatus status,
            Pageable pageable
    );

    Page<ComplianceAlert> findByAlertTypeOrderByCreatedAtDesc(
            AmlAlertType alertType,
            Pageable pageable
    );

    boolean existsByCustomer_IdAndTriggeringTransaction_IdAndAlertType(
            UUID customerId,
            UUID transactionId,
            AmlAlertType alertType
    );


    /**
     * Returns STR-required cases assigned to the given Principal Officer that
     * remain in REPORTING and do not yet have a report draft. The fetch graph
     * keeps the customer and triggering transaction available to the response mapper.
     */
    @EntityGraph(attributePaths = {"customer", "triggeringTransaction"})
    @Query("""
            SELECT ca
            FROM ComplianceAlert ca
            WHERE ca.status = :alertStatus
              AND EXISTS (
                  SELECT r.id
                  FROM PrincipalOfficerReview r
                  WHERE r.complianceAlert = ca
                    AND r.principalOfficer.id = :principalOfficerId
                    AND r.decision = :decision
              )
              AND NOT EXISTS (
                  SELECT sr.id
                  FROM StrReport sr
                  WHERE sr.principalOfficerReview.complianceAlert = ca
              )
            """)
    Page<ComplianceAlert> findPendingStrDraftAlerts(
            @Param("principalOfficerId") UUID principalOfficerId,
            @Param("decision") PrincipalOfficerDecision decision,
            @Param("alertStatus") ComplianceAlertStatus alertStatus,
            Pageable pageable
    );

    // Lock a compliance alert while a decision is being recorded.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT ca
            FROM ComplianceAlert ca
            WHERE ca.id = :alertId
            """)
    Optional<ComplianceAlert> findByIdForUpdate(
            @Param("alertId") UUID alertId
    );

    // Compliance dashboard counts.
    long countByStatus(ComplianceAlertStatus status);


    @EntityGraph(attributePaths = {
            "customer",
            "customer.user",
            "triggeringTransaction"
    })
    Page<ComplianceAlert>
    findByInvestigationCase_IdOrderByCreatedAtDesc(
            UUID caseId,
            Pageable pageable
    );

    long countByInvestigationCase_Id(UUID caseId);

    boolean existsByInvestigationCase_IdAndStatusIn(
            UUID caseId,
            java.util.Collection<ComplianceAlertStatus> statuses
    );


}
