package org.bank.bms.loan.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.UUID;

public record LoanRepaymentRequestDto(

        @NotNull(message = "Loan ID is required")
        UUID loanId,

        @NotNull(message = "Account ID is required")
        UUID accountId,

        LoanRepaymentMode repaymentMode,

        @NotBlank(message = "Transaction PIN is required")
        @Pattern(
                regexp = "^[0-9]{6}$",
                message = "Transaction PIN must contain exactly 6 digits"
        )
        String transactionPin

) {
        public LoanRepaymentRequestDto {
                if (repaymentMode == null) {
                        repaymentMode = LoanRepaymentMode.EMI;
                }
        }

        // Backward-compatible constructors for existing internal call sites.
        // A request submitted through the validated API must provide a PIN.
        public LoanRepaymentRequestDto(UUID loanId, UUID accountId) {
                this(loanId, accountId, LoanRepaymentMode.EMI, null);
        }

        public LoanRepaymentRequestDto(
                UUID loanId,
                UUID accountId,
                LoanRepaymentMode repaymentMode
        ) {
                this(loanId, accountId, repaymentMode, null);
        }
}
