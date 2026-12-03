package org.bank.bms.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

public record CustomerProfileRequestDto(

        @NotBlank(message = "Phone number is required")
        @Pattern(
                regexp = "^(\\+91|0)?[6-9]\\d{9}$",
                message = "Please provide a valid 10-digit Indian mobile number"
        )
        String phone,

        @NotNull(message = "Date of birth is required")
        LocalDate dateOfBirth,

        @NotBlank(message = "Address line is required")
        String addressLine,

        @NotBlank(message = "City is required")
        String city,

        @NotBlank(message = "Postal code is required")
        String postalCode
) {}