
package org.bank.bms.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SetupPinRequestDto(
        @NotBlank(message = "Transaction PIN is required")
        @Pattern(
                regexp = "^[0-9]{6}$",
                message = "Transaction PIN must contain exactly 6 digits"
        )
        String pin
) {}
