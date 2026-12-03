package org.bank.bms.transaction.dto;

import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TransactionHistoryResponseDto(
        UUID transactionId,
        TransactionType transactionType,
        String fromAccountNumber,
        String toAccountNumber,
        BigDecimal amount,
        TransactionStatus status,
        FraudStatus fraudStatus,
        OffsetDateTime createdAt
) {
}
