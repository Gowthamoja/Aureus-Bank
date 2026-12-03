package org.bank.bms.compliance.repository;

import org.bank.bms.compliance.entity.PrincipalOfficerReview;
import org.bank.bms.compliance.entity.PrincipalOfficerDecision;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface PrincipalOfficerReviewRepository
        extends JpaRepository<PrincipalOfficerReview, UUID> {

    Optional<PrincipalOfficerReview> findByComplianceAlert_Id(UUID alertId);

    boolean existsByComplianceAlert_Id(UUID alertId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT r
            FROM PrincipalOfficerReview r
            WHERE r.complianceAlert.id = :alertId
            """)
    Optional<PrincipalOfficerReview> findByComplianceAlert_IdForUpdate(
            @Param("alertId") UUID alertId
    );

    Page<PrincipalOfficerReview> findByDecisionOrderByReviewedAtDesc(
            PrincipalOfficerDecision decision,
            Pageable pageable
    );
}
