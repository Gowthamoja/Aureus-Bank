
package org.bank.bms.account.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.bank.bms.account.entity.AccountType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CreateAccountRequestDtoTest {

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
    void shouldCreateRequest_whenAccountTypeIsValid() {
        CreateAccountRequestDto request =
                new CreateAccountRequestDto(AccountType.SAVINGS);

        assertEquals(AccountType.SAVINGS, request.accountType());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldFailValidation_whenAccountTypeIsNull() {
        CreateAccountRequestDto request =
                new CreateAccountRequestDto(null);

        assertFalse(validator.validate(request).isEmpty());
    }
}
