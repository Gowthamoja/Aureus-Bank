package org.bank.bms.account.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record AccountStatusUpdateRequestDto(
        @NotNull(message = "Account status action is required")
        AccountStatusAction action,

        @NotBlank(message = "A reason is required for account status changes")
        @Size(min = 3, max = 500, message = "Reason must contain between 3 and 500 characters")
        String reason
) {
    public enum AccountStatusAction {
        FREEZE,
        UNFREEZE,
        CLOSE
    }
}
