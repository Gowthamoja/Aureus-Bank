package org.bank.bms.user.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomerProfileRequestDtoTest {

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
    void shouldAcceptValidDto() {
        CustomerProfileRequestDto request = new CustomerProfileRequestDto(
                "9876543210",
                LocalDate.of(1990, 1, 1),
                "123 Street",
                "Hyderabad",
                "500001"
        );
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectInvalidPhone() {
        CustomerProfileRequestDto request = new CustomerProfileRequestDto(
                "12345",
                LocalDate.of(1990, 1, 1),
                "123 Street",
                "Hyderabad",
                "500001"
        );
        Set<ConstraintViolation<CustomerProfileRequestDto>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
    }
}