package org.bank.bms.compliance.dto;

import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record AmlCaseTransactionResponseDto(
        UUID transactionId,
        TransactionType transactionType,
        String fromAccountNumber,
        String toAccountNumber,
        BigDecimal amount,
        TransactionStatus status,
        Integer fraudScore,
        FraudStatus fraudStatus,
        OffsetDateTime createdAt,
        OffsetDateTime completedAt
) {
}
