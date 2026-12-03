package org.bank.bms.loan.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record LoanReviewRequestDto(

        @NotNull(message = "Approval decision is required")
        Boolean approved,

        @DecimalMin(value = "1.00", message = "Approved amount must be greater than zero")
        @Digits(integer = 17, fraction = 2,
                message = "Approved amount must have no more than 2 decimal places")
        BigDecimal approvedAmount,

        @DecimalMin(value = "0.00", message = "Interest rate cannot be negative")
        @Digits(integer = 3, fraction = 2,
                message = "Annual interest rate must have no more than 2 decimal places")
        BigDecimal annualInterestRate,

        @Size(max = 500, message = "Rejection reason cannot exceed 500 characters")
        String rejectionReason

) {}