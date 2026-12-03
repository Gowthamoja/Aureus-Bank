package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.AmlAlertType;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record ComplianceAlertResponseDto(

        UUID id,

        UUID customerId,

        String customerName,

        UUID triggeringTransactionId,

        AmlAlertType alertType,

        String description,

        ComplianceAlertStatus status,

        String investigationNotes,

        UUID reviewedByUserId,

        OffsetDateTime reviewedAt,

        OffsetDateTime createdAt,

        OffsetDateTime updatedAt

) {
}
