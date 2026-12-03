package org.bank.bms.transaction.dto;

import org.bank.bms.transaction.entity.StaffVerificationMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record WithdrawalRequestDto(
        @NotBlank(message = "Account number is required")
        String accountNumber,

        @NotNull(message = "Withdrawal amount is required")
        @DecimalMin(value = "0.01", message = "Withdrawal amount must be greater than zero")
        @Digits(integer = 17, fraction = 2, message = "Withdrawal amount must have no more than 2 decimal places")
        BigDecimal amount,

        // Required by TransactionService for CUSTOMER withdrawals; optional at DTO level
        // because BANK_STAFF withdrawals use a recorded identity-verification attestation.
        @Pattern(regexp = "^[0-9]{6}$", message = "Transaction PIN must contain exactly 6 digits")
        String transactionPin,

        // Conditional BANK_STAFF-only attestation. Never accept these values as a substitute
        // for customer PIN validation on CUSTOMER-initiated withdrawals.
        Boolean customerIdentityVerified,

        StaffVerificationMethod verificationMethod,

        @Size(max = 100, message = "Verification reference cannot exceed 100 characters")
        String verificationReference,

        @Size(min = 10, max = 500, message = "Verification notes must contain between 10 and 500 characters")
        String verificationNotes
) {
}
