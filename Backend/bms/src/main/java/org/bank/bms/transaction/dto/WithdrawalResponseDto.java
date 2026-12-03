package org.bank.bms.transaction.dto;

import org.bank.bms.transaction.entity.TransactionStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record WithdrawalResponseDto(

        UUID transactionId,

        String accountNumber,

        BigDecimal amount,

        TransactionStatus status,

        OffsetDateTime createdAt

) {
}