package org.bank.bms.kyc.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record KycSubmissionRequestDto(

        @NotBlank(message = "Document type is required")
        @Pattern(
                regexp = "PASSPORT|DRIVING_LICENSE|VOTER_ID",
                message = "Document type must be PASSPORT, DRIVING_LICENSE, or VOTER_ID"
        )
        String documentType,

        @NotBlank(message = "Document number is required")
        @Size(
                max = 100,
                message = "Document number cannot exceed 100 characters"
        )
        String documentNumber

) {
}