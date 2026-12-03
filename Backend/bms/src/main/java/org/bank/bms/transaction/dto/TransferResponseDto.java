package org.bank.bms.transaction.dto;

import org.bank.bms.transaction.entity.TransactionStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TransferResponseDto(

        UUID transactionId,

        String fromAccountNumber,

        String toAccountNumber,

        BigDecimal amount,

        TransactionStatus status,

        OffsetDateTime createdAt

) {
}