package org.bank.bms.transaction.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class TransferRequestDtoTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    @Test
    void shouldCreateRequestWithValidValues() {
        TransferRequestDto request = new TransferRequestDto(
                "1234567890",
                "9876543210",
                new BigDecimal("500.00"),
                "123456"
        );

        assertEquals("1234567890", request.fromAccountNumber());
        assertEquals("9876543210", request.toAccountNumber());
        assertEquals(new BigDecimal("500.00"), request.amount());
        assertEquals("123456", request.transactionPin());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenFromAccountNumberIsBlank() {
        TransferRequestDto request = new TransferRequestDto(
                "",
                "9876543210",
                new BigDecimal("500.00"),
                "123456"
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenToAccountNumberIsBlank() {
        TransferRequestDto request = new TransferRequestDto(
                "1234567890",
                "",
                new BigDecimal("500.00"),
                "123456"
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAmountIsNull() {
        TransferRequestDto request = new TransferRequestDto(
                "1234567890",
                "9876543210",
                null,
                "123456"
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenTransactionPinIsBlank() {
        TransferRequestDto request = new TransferRequestDto(
                "1234567890",
                "9876543210",
                new BigDecimal("500.00"),
                ""
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenTransactionPinInvalidPattern() {
        TransferRequestDto request = new TransferRequestDto(
                "1234567890",
                "9876543210",
                new BigDecimal("500.00"),
                "12"
        );

        assertFalse(validator.validate(request).isEmpty());
    }
    @Test
    void shouldRejectAmountWithMoreThanTwoDecimalPlaces() {
        TransferRequestDto request = new TransferRequestDto(
                "1234567890", "9876543210", new BigDecimal("500.001"), "123456"
        );
        assertTrue(validator.validate(request).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("amount")));
    }

}