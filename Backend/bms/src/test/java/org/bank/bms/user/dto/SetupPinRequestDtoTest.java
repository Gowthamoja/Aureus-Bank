package org.bank.bms.user.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SetupPinRequestDtoTest {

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
    void shouldRejectFourDigitPin() {
        SetupPinRequestDto request = new SetupPinRequestDto("1234");
        assertFalse(validator.validate(request).isEmpty());
    }

    @Test
    void shouldAcceptSixDigitPin() {
        SetupPinRequestDto request = new SetupPinRequestDto("123456");
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectNonNumericPin() {
        SetupPinRequestDto request = new SetupPinRequestDto("abcd");
        Set<ConstraintViolation<SetupPinRequestDto>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
    }
}