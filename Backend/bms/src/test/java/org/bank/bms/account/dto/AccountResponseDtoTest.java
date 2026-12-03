
package org.bank.bms.account.dto;

import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AccountResponseDtoTest {

    @Test
    void shouldCreateResponseWithCorrectValues() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        OffsetDateTime createdAt = OffsetDateTime.now();

        AccountResponseDto response = new AccountResponseDto(
                id,
                customerId,
                "100123456789",
                AccountType.SAVINGS,
                BigDecimal.ZERO,
                AccountStatus.ACTIVE,
                "INR",
                createdAt
        );

        assertEquals(id, response.id());
        assertEquals(customerId, response.customerId());
        assertEquals("100123456789", response.accountNumber());
        assertEquals(AccountType.SAVINGS, response.accountType());
        assertEquals(BigDecimal.ZERO, response.balance());
        assertEquals(AccountStatus.ACTIVE, response.status());
        assertEquals("INR", response.currency());
        assertEquals(createdAt, response.createdAt());
    }
}
