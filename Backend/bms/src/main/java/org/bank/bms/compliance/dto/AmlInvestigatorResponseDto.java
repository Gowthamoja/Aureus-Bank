package org.bank.bms.compliance.dto;

import java.util.UUID;

public record AmlInvestigatorResponseDto(
        UUID id,
        String email
) {
}
