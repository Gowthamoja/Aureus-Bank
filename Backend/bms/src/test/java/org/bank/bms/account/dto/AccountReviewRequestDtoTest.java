
package org.bank.bms.account.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AccountReviewRequestDtoTest {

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
    void shouldCreateRequest_whenDecisionIsApprove() {
        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        assertEquals(
                AccountReviewRequestDto.AccountReviewDecision.APPROVE,
                request.decision());
        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void shouldCreateRequest_whenDecisionIsReject() {
        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.REJECT, "Reviewed after document verification");

        assertEquals(
                AccountReviewRequestDto.AccountReviewDecision.REJECT,
                request.decision());
        assertTrue(validator.validate(request).isEmpty());
    }
}
