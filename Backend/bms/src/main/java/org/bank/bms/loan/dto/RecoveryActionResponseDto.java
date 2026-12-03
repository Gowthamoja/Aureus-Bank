package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LoanRecoveryActionType;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

public record RecoveryActionResponseDto(
        UUID id,
        UUID loanId,
        UUID employeeUserId,
        String employeeEmail,
        LoanRecoveryActionType actionType,
        String notes,
        LocalDate promisedPaymentDate,
        OffsetDateTime createdAt
) {
}
