
package org.bank.bms.account.dto;

import jakarta.validation.constraints.NotNull;
import org.bank.bms.account.entity.AccountType;

public record CreateAccountRequestDto(
        @NotNull(message = "Account type is required")
        AccountType accountType
) {
}
