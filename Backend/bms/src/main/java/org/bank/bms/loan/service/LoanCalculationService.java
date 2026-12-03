
package org.bank.bms.loan.service;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

@Service
public class LoanCalculationService {

    private static final MathContext CALCULATION_CONTEXT =
            MathContext.DECIMAL128;

    public BigDecimal calculateEmi(
            BigDecimal principal,
            BigDecimal annualInterestRate,
            int tenureMonths
    ) {

        BigDecimal monthlyRate = annualInterestRate.divide(
                BigDecimal.valueOf(1200),
                CALCULATION_CONTEXT
        );

        // If the interest rate is 0%, EMI is simply principal / tenure
        if (monthlyRate.compareTo(BigDecimal.ZERO) == 0) {
            return principal.divide(
                    BigDecimal.valueOf(tenureMonths),
                    2,
                    RoundingMode.HALF_UP
            );
        }

        // Calculate (1 + monthly rate) ^ tenure using BigDecimal
        BigDecimal onePlusRate = BigDecimal.ONE.add(
                monthlyRate,
                CALCULATION_CONTEXT
        );

        BigDecimal power = onePlusRate.pow(
                tenureMonths,
                CALCULATION_CONTEXT
        );

        // EMI = P * r * (1 + r)^n / ((1 + r)^n - 1)
        BigDecimal numerator = principal
                .multiply(monthlyRate, CALCULATION_CONTEXT)
                .multiply(power, CALCULATION_CONTEXT);

        BigDecimal denominator = power.subtract(
                BigDecimal.ONE,
                CALCULATION_CONTEXT
        );

        return numerator.divide(
                denominator,
                CALCULATION_CONTEXT
        ).setScale(2, RoundingMode.HALF_UP);
    }
}
