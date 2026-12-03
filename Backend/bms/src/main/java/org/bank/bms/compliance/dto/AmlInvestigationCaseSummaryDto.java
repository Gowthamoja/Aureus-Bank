package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.AmlCasePriority;
import org.bank.bms.compliance.entity.AmlCaseStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AmlInvestigationCaseSummaryDto(
        UUID id,
        String caseReference,
        UUID customerId,
        String customerName,
        String customerEmail,
        AmlCaseStatus status,
        AmlCasePriority priority,
        UUID assignedToUserId,
        String assignedToEmail,
        Long alertCount,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
