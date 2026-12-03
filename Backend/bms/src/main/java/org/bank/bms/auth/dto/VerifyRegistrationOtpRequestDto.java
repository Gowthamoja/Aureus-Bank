
package org.bank.bms.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record VerifyRegistrationOtpRequestDto(

        @NotBlank(message = "Email is required")
        @Email(message = "Please provide a valid email address")
        String email,

        @NotBlank(message = "OTP code is required")
        @Pattern(
                regexp = "^[0-9]{6}$",
                message = "OTP must be a 6-digit numeric code"
        )
        String otpCode,

        @NotBlank(message = "Password is required")
        @Size(
                min = 8,
                message = "Password must be at least 8 characters long"
        )
        String password

) {
}
