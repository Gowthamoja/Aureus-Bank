package org.bank.bms.loan.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoanCalculationServiceTest {

    private LoanCalculationService service;

    @BeforeEach
    void setUp() {
        service = new LoanCalculationService();
    }

    @Test
    void calculateEmi_shouldCalculateStandardMonthlyEmi() {
        BigDecimal emi = service.calculateEmi(
                new BigDecimal("100000"),
                new BigDecimal("12"),
                12
        );

        assertEquals(new BigDecimal("8884.88"), emi);
    }

    @Test
    void calculateEmi_shouldDividePrincipalEvenlyWhenInterestIsZero() {
        BigDecimal emi = service.calculateEmi(
                new BigDecimal("12000"),
                BigDecimal.ZERO,
                12
        );

        assertEquals(new BigDecimal("1000.00"), emi);
    }

    @Test
    void calculateEmi_shouldRoundToTwoDecimalPlaces() {
        BigDecimal emi = service.calculateEmi(
                new BigDecimal("10000"),
                new BigDecimal("10"),
                7
        );

        assertEquals(2, emi.scale());
    }
}
