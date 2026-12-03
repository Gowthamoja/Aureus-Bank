package org.bank.bms.transaction.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record DepositRequestDto(

        @NotBlank
        String accountNumber,

        @NotNull
        @DecimalMin(value = "0.01", message = "Deposit amount must be greater than zero")
        @Digits(integer = 17, fraction = 2,
                message = "Deposit amount must have no more than 2 decimal places")
        BigDecimal amount

) {
}