package org.bank.bms.transaction.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class DepositRequestDtoTest {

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

        DepositRequestDto request = new DepositRequestDto(
                "1234567890",
                new BigDecimal("500.00")
        );

        assertEquals("1234567890", request.accountNumber());
        assertEquals(new BigDecimal("500.00"), request.amount());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAccountNumberIsBlank() {

        DepositRequestDto request = new DepositRequestDto(
                "",
                new BigDecimal("500.00")
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAmountIsNull() {

        DepositRequestDto request = new DepositRequestDto(
                "1234567890",
                null
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAmountIsZero() {

        DepositRequestDto request = new DepositRequestDto(
                "1234567890",
                BigDecimal.ZERO
        );

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAmountIsNegative() {

        DepositRequestDto request = new DepositRequestDto(
                "1234567890",
                new BigDecimal("-100.00")
        );

        assertFalse(validator.validate(request).isEmpty());
    }
    @Test
    void shouldAcceptAmountWithOneDecimalPlace() {
        DepositRequestDto request = new DepositRequestDto(
                "1234567890", new BigDecimal("500.5")
        );
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectAmountWithMoreThanTwoDecimalPlaces() {
        DepositRequestDto request = new DepositRequestDto(
                "1234567890", new BigDecimal("500.001")
        );
        assertTrue(validator.validate(request).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("amount")));
    }

}