package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.AmlCasePriority;
import org.bank.bms.compliance.entity.AmlCaseStatus;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AmlInvestigationCaseResponseDto(
        UUID id,
        String caseReference,
        UUID customerId,
        String customerName,
        String customerEmail,
        String customerPhone,
        AmlCaseStatus status,
        AmlCasePriority priority,
        UUID assignedToUserId,
        String assignedToEmail,
        UUID openedByUserId,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime closedAt,
        Long version,
        boolean hasPriorDecision,
        List<AmlCaseAlertResponseDto> alerts,
        List<AmlCaseTransactionResponseDto> transactions,
        List<AmlCaseActivityResponseDto> activities
) {
}
