package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.PrincipalOfficerDecision;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ComplianceDtoValidationTest {
    private static Validator validator;
    private static jakarta.validation.ValidatorFactory factory;

    @BeforeAll static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }
    @AfterAll static void closeValidator() { factory.close(); }

    @Test void investigationRequest_shouldRejectBlankNotes() {
        assertThat(validator.validate(new ComplianceInvestigationRequestDto("  "))).isNotEmpty();
    }

    @Test void investigationRequest_shouldAcceptNonBlankNotes() {
        assertThat(validator.validate(new ComplianceInvestigationRequestDto("Reviewed"))).isEmpty();
    }

    @Test void principalOfficerDecision_shouldRequireDecisionAndNotes() {
        assertThat(validator.validate(new PrincipalOfficerDecisionRequestDto(null, " "))).hasSize(2);
    }

    @Test void principalOfficerDecision_shouldAcceptValidRequest() {
        assertThat(validator.validate(new PrincipalOfficerDecisionRequestDto(
                PrincipalOfficerDecision.STR_REQUIRED, "Reasoned decision"))).isEmpty();
    }

    @Test void strReportRequest_shouldRejectBlankDetails() {
        assertThat(validator.validate(new StrReportRequestDto(" "))).isNotEmpty();
    }

    @Test void strReportRequest_shouldAcceptValidDetails() {
        assertThat(validator.validate(new StrReportRequestDto("Report narrative"))).isEmpty();
    }
}
