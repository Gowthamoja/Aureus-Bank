package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ComplianceInvestigationRequestDto(

        @NotBlank(message = "Investigation notes cannot be empty")
        @Size(
                max = 2000,
                message = "Investigation notes cannot exceed 2000 characters"
        )
        String investigationNotes

) {
}
