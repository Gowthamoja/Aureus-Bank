package org.bank.bms.loan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record DefaultLoanRequestDto(
        @NotBlank(message = "Default reason is required")
        @Size(max = 2000, message = "Default reason cannot exceed 2000 characters")
        String reason
) {
}
