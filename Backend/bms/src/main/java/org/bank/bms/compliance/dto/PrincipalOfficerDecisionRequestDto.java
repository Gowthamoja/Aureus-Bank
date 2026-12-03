package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.bank.bms.compliance.entity.PrincipalOfficerDecision;

public record PrincipalOfficerDecisionRequestDto(

        @NotNull(message = "Principal Officer decision is required")
        PrincipalOfficerDecision decision,

        @NotBlank(message = "Decision notes cannot be empty")
        @Size(
                max = 2000,
                message = "Decision notes cannot exceed 2000 characters"
        )
        String decisionNotes

) {}
