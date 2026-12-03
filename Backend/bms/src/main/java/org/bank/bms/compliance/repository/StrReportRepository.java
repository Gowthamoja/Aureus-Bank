
package org.bank.bms.compliance.repository;

import org.bank.bms.compliance.entity.StrReport;
import org.bank.bms.compliance.entity.StrReportStatus;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;

import java.util.Optional;
import java.util.UUID;

public interface StrReportRepository
        extends JpaRepository<StrReport, UUID> {

    Optional<StrReport> findByPrincipalOfficerReview_Id(UUID reviewId);

    Optional<StrReport> findByReportReference(String reportReference);

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    Page<StrReport> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    Page<StrReport> findByStatusOrderByCreatedAtDesc(
            StrReportStatus status,
            Pageable pageable
    );

    boolean existsByPrincipalOfficerReview_Id(UUID reviewId);

    // =========================================================
    // PRINCIPAL OFFICER OWNERSHIP FILTERS
    // =========================================================

    Optional<StrReport> findByIdAndPrincipalOfficerReview_PrincipalOfficer_Id(
            UUID reportId,
            UUID principalOfficerId
    );

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    Page<StrReport> findByPrincipalOfficerReview_PrincipalOfficer_IdOrderByCreatedAtDesc(
            UUID principalOfficerId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    Page<StrReport> findByPrincipalOfficerReview_PrincipalOfficer_IdAndStatusOrderByCreatedAtDesc(
            UUID principalOfficerId,
            StrReportStatus status,
            Pageable pageable
    );

    // =========================================================
    // LOCK REPORT FOR UPDATE
    // =========================================================

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT sr
            FROM StrReport sr
            JOIN sr.principalOfficerReview r
            WHERE sr.id = :reportId
            AND r.principalOfficer.id = :principalOfficerId
            """)
    Optional<StrReport> findByIdAndPrincipalOfficerReview_PrincipalOfficer_IdForUpdate(
            @Param("reportId") UUID reportId,
            @Param("principalOfficerId") UUID principalOfficerId
    );
    boolean existsByInvestigationCase_Id(UUID caseId);

    @EntityGraph(attributePaths = {
            "principalOfficerReview",
            "principalOfficerReview.complianceAlert",
            "principalOfficerReview.principalOfficer",
            "investigationCase",
            "investigationCase.principalOfficerReview",
            "investigationCase.principalOfficerReview.principalOfficer",
            "preparedBy"
    })
    @Query("""
            SELECT sr
            FROM StrReport sr
            WHERE sr.id = :reportId
            """)
    Optional<StrReport> findDetailedById(
            @Param("reportId") UUID reportId
    );

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT sr
            FROM StrReport sr
            WHERE sr.id = :reportId
            """)
    Optional<StrReport> findByIdForUpdate(
            @Param("reportId") UUID reportId
    );

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    @Query("""
            SELECT sr
            FROM StrReport sr
            JOIN sr.investigationCase caseEntity
            JOIN caseEntity.principalOfficerReview caseReview
            WHERE caseReview.principalOfficer.id = :officerId
            ORDER BY sr.createdAt DESC
            """)
    Page<StrReport> findReportsForPrincipalOfficer(
            @Param("officerId") UUID officerId,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"preparedBy", "investigationCase"})
    @Query("""
            SELECT sr
            FROM StrReport sr
            JOIN sr.investigationCase caseEntity
            JOIN caseEntity.principalOfficerReview caseReview
            WHERE caseReview.principalOfficer.id = :officerId
              AND sr.status = :status
            ORDER BY sr.createdAt DESC
            """)
    Page<StrReport> findReportsForPrincipalOfficerByStatus(
            @Param("officerId") UUID officerId,
            @Param("status") StrReportStatus status,
            Pageable pageable
    );

}
