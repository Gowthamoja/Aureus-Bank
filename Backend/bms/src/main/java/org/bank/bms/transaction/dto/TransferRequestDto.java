package org.bank.bms.transaction.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.math.BigDecimal;

public record TransferRequestDto(

        @NotBlank(message = "Source account number is required")
        String fromAccountNumber,

        @NotBlank(message = "Destination account number is required")
        String toAccountNumber,

        @NotNull(message = "Transfer amount is required")
        @DecimalMin(value = "0.01", message = "Transfer amount must be greater than zero")
        @Digits(integer = 17, fraction = 2,
                message = "Transfer amount must have no more than 2 decimal places")
        BigDecimal amount,

        @NotBlank(message = "Transaction PIN is required")
        @Pattern(
                regexp = "^[0-9]{6}$",
                message = "Transaction PIN must contain exactly 6 digits"
        )
        String transactionPin

) {
}