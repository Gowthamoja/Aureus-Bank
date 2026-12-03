package org.bank.bms.account.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AccountReviewRequestDto(
        @NotNull(message = "Decision is required")
        AccountReviewDecision decision,

        @Size(max = 500, message = "Review reason cannot exceed 500 characters")
        String reason
) {
    public enum AccountReviewDecision {
        APPROVE,
        REJECT
    }
}
