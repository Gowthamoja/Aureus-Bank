package org.bank.bms.compliance.repository;

import org.bank.bms.compliance.entity.AmlCaseActivity;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AmlCaseActivityRepository
        extends JpaRepository<AmlCaseActivity, UUID> {

    @EntityGraph(attributePaths = {"actor"})
    List<AmlCaseActivity>
    findTop100ByInvestigationCase_IdOrderByCreatedAtDesc(
            UUID caseId
    );

    long countByInvestigationCase_Id(UUID caseId);
}
