package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanRecoveryActionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record RecoveryActionRequestDto(
        @NotNull(message = "Recovery action type is required")
        LoanRecoveryActionType actionType,

        @NotBlank(message = "Recovery notes are required")
        @Size(max = 2000, message = "Recovery notes cannot exceed 2000 characters")
        String notes,

        LocalDate promisedPaymentDate
) {
}
