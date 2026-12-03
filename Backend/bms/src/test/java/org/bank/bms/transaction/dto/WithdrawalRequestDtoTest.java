package org.bank.bms.transaction.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class WithdrawalRequestDtoTest {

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
        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                new BigDecimal("500.00"),
                "123456"
                , null, null, null, null);

        assertEquals("1234567890", request.accountNumber());
        assertEquals(new BigDecimal("500.00"), request.amount());
        assertEquals("123456", request.transactionPin());

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAccountNumberIsBlank() {
        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "",
                new BigDecimal("500.00"),
                "123456"
                , null, null, null, null);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAmountIsNull() {
        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                null,
                "123456"
                , null, null, null, null);

        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenTransactionPinIsBlank() {
        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                new BigDecimal("500.00"),
                ""
                , null, null, null, null);

        assertFalse(validator.validate(request).isEmpty());
    }
    @Test
    void shouldRejectAmountWithMoreThanTwoDecimalPlaces() {
        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890", new BigDecimal("500.001"), "123456"
                , null, null, null, null);
        assertTrue(validator.validate(request).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("amount")));
    }


    @Test
    void shouldRejectVerificationNotesShorterThanTenCharacters() {
        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                new BigDecimal("500.00"),
                null,
                true,
                org.bank.bms.transaction.entity.StaffVerificationMethod.OTHER,
                null,
                "Too short"
        );

        assertTrue(validator.validate(request).stream()
                .anyMatch(violation ->
                        violation.getPropertyPath().toString().equals("verificationNotes")));
    }

}
