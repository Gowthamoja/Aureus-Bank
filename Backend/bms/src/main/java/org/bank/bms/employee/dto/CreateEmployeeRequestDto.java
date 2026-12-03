
package org.bank.bms.employee.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateEmployeeRequestDto(

        @NotBlank(message = "Email is required")
        @Email(message = "Please provide a valid email address")
        @Size(max = 255, message = "Email cannot exceed 255 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 8, max = 128,
                message = "Password must be between 8 and 128 characters long")
        String password,

        @NotBlank(message = "First name is required")
        @Size(max = 100, message = "First name cannot exceed 100 characters")
        String firstName,

        @NotBlank(message = "Last name is required")
        @Size(max = 100, message = "Last name cannot exceed 100 characters")
        String lastName,

        @NotBlank(message = "Employee number is required")
        @Size(max = 50, message = "Employee number cannot exceed 50 characters")
        String employeeNumber,

        @NotBlank(message = "Role is required")
        @Pattern(
                regexp = "BANK_STAFF|KYC_REVIEWER|COMPLIANCE_OFFICER|PRINCIPAL_OFFICER",
                message = "Invalid employee role"
        )
        String role

) {
}
