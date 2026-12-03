
package org.bank.bms.kyc.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record KycReviewRequestDto(

        @NotBlank(message = "Decision is required")
        @Pattern(
                regexp = "VERIFIED|REJECTED|REQUIRES_CORRECTION",
                message = "Decision must be VERIFIED, REJECTED, or REQUIRES_CORRECTION"
        )
        String decision,

        @Size(max = 500, message = "Comments cannot exceed 500 characters")
        String comments

) {}
