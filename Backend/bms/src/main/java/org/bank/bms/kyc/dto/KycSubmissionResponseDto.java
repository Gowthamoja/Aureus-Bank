
package org.bank.bms.kyc.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public record KycSubmissionResponseDto(
        UUID id,
        UUID customerId,
        String documentType,
        String documentNumber,
        String status,
        OffsetDateTime submittedAt,
        OffsetDateTime updatedAt
) {
}
