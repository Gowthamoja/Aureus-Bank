package org.bank.bms.loan.dto;

import org.bank.bms.loan.entity.LatePaymentChargeStatus;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record LatePaymentChargeResponseDto(
        UUID id,
        UUID loanId,
        UUID repaymentScheduleId,
        Integer emiNumber,
        BigDecimal chargePercentage,
        BigDecimal amount,
        LatePaymentChargeStatus status,
        OffsetDateTime assessedAt,
        OffsetDateTime paidAt
) {
}
