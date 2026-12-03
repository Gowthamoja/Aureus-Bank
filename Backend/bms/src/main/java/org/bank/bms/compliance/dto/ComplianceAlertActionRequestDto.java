package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.Size;

public record ComplianceAlertActionRequestDto(

        @Size(
                max = 2000,
                message = "Notes cannot exceed 2000 characters"
        )
        String notes

) {
}
