package org.bank.bms.account.dto;

import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AccountStaffSummaryDto(
        UUID accountId,
        UUID customerId,
        String customerName,
        String email,
        String phone,
        String accountNumber,
        AccountType accountType,
        BigDecimal balance,
        AccountStatus status,
        String currency,
        OffsetDateTime createdAt
) {
}
