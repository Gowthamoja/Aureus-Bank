package org.bank.bms.transaction.dto;

import org.bank.bms.transaction.entity.TransactionStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class TransferResponseDtoTest {

    @Test
    void shouldCreateResponseWithValidValues() {
        UUID transactionId = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now();

        TransferResponseDto response = new TransferResponseDto(
                transactionId,
                "1234567890",
                "9876543210",
                new BigDecimal("500.00"),
                TransactionStatus.COMPLETED,
                createdAt
        );

        assertEquals(transactionId, response.transactionId());
        assertEquals("1234567890", response.fromAccountNumber());
        assertEquals("9876543210", response.toAccountNumber());
        assertEquals(new BigDecimal("500.00"), response.amount());
        assertEquals(TransactionStatus.COMPLETED, response.status());
        assertEquals(createdAt, response.createdAt());
    }
}