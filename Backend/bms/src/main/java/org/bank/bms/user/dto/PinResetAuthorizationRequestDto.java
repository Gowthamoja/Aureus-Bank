package org.bank.bms.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PinResetAuthorizationRequestDto(
        @NotBlank(message = "A reset reason is required")
        @Size(max = 500, message = "Reset reason cannot exceed 500 characters")
        String reason
) {
}
