package org.bank.bms.audit.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AuditLogResponseDto(
        UUID id,
        UUID actorUserId,
        String actorEmail,
        String actorRole,
        String action,
        String entityType,
        UUID entityId,
        String description,
        String ipAddress,
        OffsetDateTime createdAt
) {
}