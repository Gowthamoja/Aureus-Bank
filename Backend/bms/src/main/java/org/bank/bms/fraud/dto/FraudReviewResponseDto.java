
package org.bank.bms.fraud.dto;

import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record FraudReviewResponseDto(
        UUID transactionId,
        TransactionType transactionType,
        String fromAccountNumber,
        String toAccountNumber,
        BigDecimal amount,
        Integer fraudScore,
        FraudStatus fraudStatus,
        TransactionStatus transactionStatus,
        OffsetDateTime createdAt,
        List<String> fraudReasons
) {}
