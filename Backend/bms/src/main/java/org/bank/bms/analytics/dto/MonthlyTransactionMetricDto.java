package org.bank.bms.analytics.dto;

import java.math.BigDecimal;

public record MonthlyTransactionMetricDto(
        String month,
        BigDecimal volume,
        long transactionCount
) {
}
