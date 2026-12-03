package org.bank.bms.compliance.repository;

import jakarta.persistence.LockModeType;
import org.bank.bms.compliance.entity.AmlCasePrincipalReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface AmlCasePrincipalReviewRepository
        extends JpaRepository<AmlCasePrincipalReview, UUID> {

    Optional<AmlCasePrincipalReview>
    findByInvestigationCase_Id(UUID caseId);

    boolean existsByInvestigationCase_Id(UUID caseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT review
            FROM AmlCasePrincipalReview review
            WHERE review.investigationCase.id = :caseId
            """)
    Optional<AmlCasePrincipalReview> findByCaseIdForUpdate(
            @Param("caseId") UUID caseId
    );
}
