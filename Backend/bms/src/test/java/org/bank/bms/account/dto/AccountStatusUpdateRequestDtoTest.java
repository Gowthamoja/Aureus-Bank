
package org.bank.bms.account.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AccountStatusUpdateRequestDtoTest {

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
    void shouldCreateRequest_whenActionIsFreeze() {
        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        assertEquals(
                AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE,
                request.action());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldCreateRequest_whenActionIsClose() {
        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.CLOSE, "Verified branch servicing reason");

        assertEquals(
                AccountStatusUpdateRequestDto.AccountStatusAction.CLOSE,
                request.action());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldRejectRequest_whenReasonIsBlank() {
        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE,
                        "   "
                );

        assertFalse(validator.validate(request).isEmpty());
    }
}
