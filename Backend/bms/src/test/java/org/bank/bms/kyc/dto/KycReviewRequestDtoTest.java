
package org.bank.bms.kyc.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

class KycReviewRequestDtoTest {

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

    private Set<ConstraintViolation<KycReviewRequestDto>> validate(
            KycReviewRequestDto request) {
        return validator.validate(request);
    }

    @Test
    void shouldAcceptVerifiedDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("VERIFIED", "Documents verified");

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldAcceptRejectedDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("REJECTED", "Invalid documents");

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldAcceptRequiresCorrectionDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto(
                        "REQUIRES_CORRECTION",
                        "Please upload a clearer document"
                );

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldRejectNullDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto(null, "Some comments");

        assertViolation(request, "decision");
    }

    @Test
    void shouldRejectBlankDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto(" ", "Some comments");

        assertViolation(request, "decision");
    }

    @Test
    void shouldRejectUnsupportedDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("PENDING", "Some comments");

        assertViolation(request, "decision");
    }

    @Test
    void shouldRejectLowercaseDecision() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("verified", "Some comments");

        assertViolation(request, "decision");
    }

    @Test
    void shouldAcceptNullComments() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("VERIFIED", null);

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldAcceptCommentsWithExactly500Characters() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("REJECTED", "A".repeat(500));

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldRejectCommentsLongerThan500Characters() {
        KycReviewRequestDto request =
                new KycReviewRequestDto("REJECTED", "A".repeat(501));

        assertViolation(request, "comments");
    }

    private void assertViolation(
            KycReviewRequestDto request,
            String expectedField) {

        Set<ConstraintViolation<KycReviewRequestDto>> violations =
                validate(request);

        assertFalse(
                violations.isEmpty(),
                "Expected a validation error for field: " + expectedField
        );

        assertTrue(
                violations.stream().anyMatch(
                        violation -> violation.getPropertyPath()
                                .toString()
                                .equals(expectedField)
                ),
                "Expected a validation error for field: " + expectedField
        );
    }
}
