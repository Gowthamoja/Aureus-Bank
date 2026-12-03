package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record ApplyLoanRequestDto(

        @NotNull(message = "Loan type is required")
        LoanType loanType,

        @NotNull(message = "Disbursement account ID is required")
        UUID accountId,

        @NotNull(message = "Requested amount is required")
        @DecimalMin(value = "1.00", message = "Loan amount must be greater than zero")
        @Digits(integer = 17, fraction = 2,
                message = "Requested loan amount must have no more than 2 decimal places")
        BigDecimal requestedAmount,

        @NotNull(message = "Loan tenure is required")
        @Min(value = 1, message = "Tenure must be at least 1 month")
        Integer tenureMonths,

        @Size(max = 500, message = "Purpose cannot exceed 500 characters")
        String purpose

) {}