package org.bank.bms.user.dto;

import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record CustomerStaffDetailsDto(
        UUID customerId,
        String firstName,
        String lastName,
        String email,
        String phone,
        String userStatus,
        boolean transactionPinConfigured,
        boolean transactionPinLocked,
        OffsetDateTime transactionPinLockedUntil,
        boolean transactionPinResetRequired,
        List<AccountSummary> accounts
) {
    public record AccountSummary(
            UUID accountId,
            String accountNumber,
            AccountType accountType,
            BigDecimal balance,
            AccountStatus status,
            String currency,
            OffsetDateTime createdAt
    ) {
    }
}
