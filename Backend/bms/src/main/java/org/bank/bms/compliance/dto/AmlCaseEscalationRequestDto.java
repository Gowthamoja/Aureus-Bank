package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AmlCaseEscalationRequestDto(

        @NotBlank(message = "An investigation summary is required")
        @Size(
                max = 4000,
                message = "Investigation summary cannot exceed 4000 characters"
        )
        String investigationSummary,

        @NotBlank(message = "A recommendation is required")
        @Size(
                max = 2000,
                message = "Recommendation cannot exceed 2000 characters"
        )
        String recommendation

) {
}
