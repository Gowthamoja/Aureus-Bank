package org.bank.bms.compliance.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AmlOutboxEventResponseDto(
        UUID id,
        UUID transactionId,
        String status,
        int attemptCount,
        OffsetDateTime nextAttemptAt,
        String lastError,
        OffsetDateTime createdAt,
        OffsetDateTime processedAt
) {
}
