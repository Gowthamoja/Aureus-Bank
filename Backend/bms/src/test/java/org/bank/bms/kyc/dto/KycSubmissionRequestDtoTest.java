package org.bank.bms.kyc.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.ConstraintViolation;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class KycSubmissionRequestDtoTest {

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

    private Set<ConstraintViolation<KycSubmissionRequestDto>> validate(
            KycSubmissionRequestDto request) {
        return validator.validate(request);
    }

    @Test
    void shouldAcceptValidRequest() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                "TEST-PASSPORT-123"
        );

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldAcceptEverySupportedDocumentType() {
        for (String documentType :
                new String[]{"PASSPORT", "DRIVING_LICENSE", "VOTER_ID"}) {

            KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                    documentType,
                    "TEST-123"
            );

            assertTrue(
                    validate(request).isEmpty(),
                    "Expected document type to be accepted: " + documentType
            );
        }
    }

    @Test
    void shouldRejectBlankDocumentType() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                " ",
                "TEST-123"
        );

        assertViolation(request, "documentType");
    }

    @Test
    void shouldRejectNullDocumentType() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                null,
                "TEST-123"
        );

        assertViolation(request, "documentType");
    }

    @Test
    void shouldRejectUnsupportedDocumentType() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PAN_CARD",
                "TEST-123"
        );

        assertViolation(request, "documentType");
    }

    @Test
    void shouldRejectLowercaseDocumentType() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "passport",
                "TEST-123"
        );

        assertViolation(request, "documentType");
    }

    @Test
    void shouldRejectBlankDocumentNumber() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                " "
        );

        assertViolation(request, "documentNumber");
    }

    @Test
    void shouldRejectNullDocumentNumber() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                null
        );

        assertViolation(request, "documentNumber");
    }

    @Test
    void shouldAcceptDocumentNumberWithExactly100Characters() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                "A".repeat(100)
        );

        assertTrue(validate(request).isEmpty());
    }

    @Test
    void shouldRejectDocumentNumberLongerThan100Characters() {
        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                "A".repeat(101)
        );

        assertViolation(request, "documentNumber");
    }

    private void assertViolation(
            KycSubmissionRequestDto request,
            String expectedField) {

        Set<ConstraintViolation<KycSubmissionRequestDto>> violations =
                validate(request);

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