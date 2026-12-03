package org.bank.bms.compliance.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record AmlCaseAssignmentRequestDto(

        @NotNull(message = "An investigator must be selected")
        UUID userId

) {
}
