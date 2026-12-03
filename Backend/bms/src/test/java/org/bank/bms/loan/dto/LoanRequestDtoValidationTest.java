package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanType;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LoanRequestDtoValidationTest {
    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void applyLoan_shouldAcceptValidRequest() {
        ApplyLoanRequestDto dto = new ApplyLoanRequestDto(LoanType.PERSONAL,
                UUID.randomUUID(), new BigDecimal("1000.00"), 12, "Education");
        assertTrue(validator.validate(dto).isEmpty());
    }

    @Test
    void applyLoan_shouldRejectMissingRequiredFields() {
        ApplyLoanRequestDto dto = new ApplyLoanRequestDto(null, null, null, null, null);
        Set<ConstraintViolation<ApplyLoanRequestDto>> violations = validator.validate(dto);
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("loanType")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("accountId")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("requestedAmount")));
    }

    @Test
    void applyLoan_shouldRejectAmountBelowMinimumAndZeroTenure() {
        ApplyLoanRequestDto dto = new ApplyLoanRequestDto(LoanType.PERSONAL,
                UUID.randomUUID(), new BigDecimal("0.99"), 0, null);
        Set<ConstraintViolation<ApplyLoanRequestDto>> violations = validator.validate(dto);
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("requestedAmount")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("tenureMonths")));
    }

    @Test
    void applyLoan_shouldRejectRequestedAmountWithMoreThanTwoDecimalPlaces() {
        ApplyLoanRequestDto dto = new ApplyLoanRequestDto(LoanType.PERSONAL,
                UUID.randomUUID(), new BigDecimal("1000.001"), 12, "Education");
        assertTrue(validator.validate(dto).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("requestedAmount")));
    }

    @Test
    void applyLoan_shouldRejectPurposeLongerThan500Characters() {
        ApplyLoanRequestDto dto = new ApplyLoanRequestDto(LoanType.PERSONAL,
                UUID.randomUUID(), new BigDecimal("1000.00"), 12, "x".repeat(501));
        assertTrue(validator.validate(dto).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("purpose")));
    }

    @Test
    void loanReview_shouldAcceptApprovalRequest() {
        LoanReviewRequestDto dto = new LoanReviewRequestDto(true,
                new BigDecimal("10000.00"), new BigDecimal("12.00"), null);
        assertTrue(validator.validate(dto).isEmpty());
    }

    @Test
    void loanReview_shouldRejectAmountsAndInterestRateWithMoreThanTwoDecimalPlaces() {
        LoanReviewRequestDto dto = new LoanReviewRequestDto(true,
                new BigDecimal("10000.001"), new BigDecimal("12.001"), null);
        Set<ConstraintViolation<LoanReviewRequestDto>> violations = validator.validate(dto);
        assertTrue(violations.stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("approvedAmount")));
        assertTrue(violations.stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("annualInterestRate")));
    }

    @Test
    void loanReview_shouldRejectNullDecision() {
        LoanReviewRequestDto dto = new LoanReviewRequestDto(null, null, null, null);
        assertTrue(validator.validate(dto).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("approved")));
    }

    @Test
    void loanReview_shouldRejectNegativeInterestRate() {
        LoanReviewRequestDto dto = new LoanReviewRequestDto(true,
                new BigDecimal("1000.00"), new BigDecimal("-0.01"), null);
        assertTrue(validator.validate(dto).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("annualInterestRate")));
    }

    @Test
    void loanReview_shouldRejectLongRejectionReason() {
        LoanReviewRequestDto dto = new LoanReviewRequestDto(false, null, null, "x".repeat(501));
        assertTrue(validator.validate(dto).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("rejectionReason")));
    }

    @Test
    void defaultRequest_shouldRejectBlankReason() {
        assertFalse(validator.validate(new DefaultLoanRequestDto("  ")).isEmpty());
    }

    @Test
    void defaultRequest_shouldRejectReasonLongerThan2000Characters() {
        assertFalse(validator.validate(new DefaultLoanRequestDto("x".repeat(2001))).isEmpty());
    }

    @Test
    void recoveryRequest_shouldRequireActionTypeAndNotes() {
        RecoveryActionRequestDto dto = new RecoveryActionRequestDto(null, " ", null);
        Set<ConstraintViolation<RecoveryActionRequestDto>> violations = validator.validate(dto);
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("actionType")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("notes")));
    }

    @Test
    void recoveryRequest_shouldRejectNotesLongerThan2000Characters() {
        RecoveryActionRequestDto dto = new RecoveryActionRequestDto(
                org.bank.bms.loan.entity.LoanRecoveryActionType.NOTE, "x".repeat(2001), null);
        assertFalse(validator.validate(dto).isEmpty());
    }

    @Test
    void repaymentRequest_shouldDefaultMissingModeToEmi() {
        LoanRepaymentRequestDto dto = new LoanRepaymentRequestDto(
                UUID.randomUUID(), UUID.randomUUID(), null, "123456");
        assertEquals(LoanRepaymentMode.EMI, dto.repaymentMode());
        assertTrue(validator.validate(dto).isEmpty());
    }

    @Test
    void repaymentRequest_shouldRejectPinWithNonDigitsOrWrongLength() {
        LoanRepaymentRequestDto dto = new LoanRepaymentRequestDto(
                UUID.randomUUID(), UUID.randomUUID(), LoanRepaymentMode.EMI, "12ab");
        assertTrue(validator.validate(dto).stream()
                .anyMatch(v -> v.getPropertyPath().toString().equals("transactionPin")));
    }

    @Test
    void repaymentRequest_shouldRejectMissingLoanAndAccountIds() {
        LoanRepaymentRequestDto dto = new LoanRepaymentRequestDto(null, null,
                LoanRepaymentMode.EMI, "123456");
        Set<ConstraintViolation<LoanRepaymentRequestDto>> violations = validator.validate(dto);
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("loanId")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("accountId")));
    }
}
