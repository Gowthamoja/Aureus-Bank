package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.AmlCaseActivityType;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AmlCaseActivityResponseDto(
        UUID id,
        AmlCaseActivityType activityType,
        String message,
        UUID actorUserId,
        String actorName,
        String actorEmail,
        String actorRole,
        UUID relatedAlertId,
        OffsetDateTime createdAt
) {
}
