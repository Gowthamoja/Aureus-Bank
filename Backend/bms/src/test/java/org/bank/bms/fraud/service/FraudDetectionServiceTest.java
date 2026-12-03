package org.bank.bms.fraud.service;

import org.bank.bms.fraud.dto.FraudEvaluationResultDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FraudDetectionServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final UUID ACCOUNT_ID = UUID.randomUUID();

    @Mock
    private TransactionRepository transactionRepository;

    private FraudDetectionService service;

    @BeforeEach
    void setUp() {
        service = new FraudDetectionService(transactionRepository);
    }

    @Test
    void evaluateTransaction_shouldReturnPassForAmountAtOrBelowFiftyThousand() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "50000.00", 0);

        assertThat(result.riskScore()).isZero();
        assertThat(result.status()).isEqualTo(FraudStatus.PASS);
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void evaluateTransaction_shouldAddFifteenPointsAboveFiftyThousand() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "50000.01", 0);

        assertThat(result.riskScore()).isEqualTo(15);
        assertThat(result.status()).isEqualTo(FraudStatus.PASS);
        assertThat(result.reasons()).hasSize(1);
    }

    @Test
    void evaluateTransaction_shouldAddThirtyFivePointsAboveOneLakh() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "100000.01", 0);

        assertThat(result.riskScore()).isEqualTo(35);
        assertThat(result.status()).isEqualTo(FraudStatus.REVIEW);
    }

    @Test
    void evaluateTransaction_shouldAddSixtyFivePointsAboveFiveLakhs() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "500000.01", 0);

        assertThat(result.riskScore()).isEqualTo(65);
        assertThat(result.status()).isEqualTo(FraudStatus.HOLD);
    }

    @Test
    void evaluateTransaction_shouldAddEightyFivePointsAboveTenLakhs() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "1000000.01", 0);

        assertThat(result.riskScore()).isEqualTo(85);
        assertThat(result.status()).isEqualTo(FraudStatus.HOLD);
    }

    @Test
    void evaluateTransaction_shouldNotApplyHigherTierAtExactThreshold() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "1000000.00", 0);

        assertThat(result.riskScore()).isEqualTo(65);
        assertThat(result.status()).isEqualTo(FraudStatus.HOLD);
    }

    @Test
    void evaluateTransaction_shouldAddVelocityPointsWhenAtLeastTwoRecentTransactionsExist() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "1000.00", 2);

        assertThat(result.riskScore()).isEqualTo(15);
        assertThat(result.status()).isEqualTo(FraudStatus.PASS);
        assertThat(result.reasons()).anyMatch(reason -> reason.contains("transaction velocity"));
    }

    @Test
    void evaluateTransaction_shouldNotAddVelocityPointsForOneRecentTransaction() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "1000.00", 1);

        assertThat(result.riskScore()).isZero();
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void evaluateTransaction_shouldAddOffHoursPointsBetweenTwoAndFiveAmIst() {
        FraudEvaluationResultDto result = evaluateAt("03:30", "1000.00", 0);

        assertThat(result.riskScore()).isEqualTo(20);
        assertThat(result.reasons()).anyMatch(reason -> reason.contains("Off-hours"));
    }

    @Test
    void evaluateTransaction_shouldNotAddOffHoursPointsAtFiveAm() {
        FraudEvaluationResultDto result = evaluateAt("05:00", "1000.00", 0);

        assertThat(result.riskScore()).isZero();
        assertThat(result.reasons()).isEmpty();
    }

    @Test
    void evaluateTransaction_shouldHoldWhenCombinedRiskScoreExceedsOneHundred() {
        FraudEvaluationResultDto result = evaluateAt("03:30", "1000000.01", 2);

        assertThat(result.riskScore()).isEqualTo(120);
        assertThat(result.status()).isEqualTo(FraudStatus.HOLD);
        assertThat(result.reasons()).hasSize(3);
    }

    @Test
    void evaluateTransaction_shouldIncreaseVelocityScoreForFourCompletedTransactions() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "1000.00", 4);

        assertThat(result.riskScore()).isEqualTo(25);
        assertThat(result.reasons()).anyMatch(reason -> reason.contains("+25 pts"));
    }

    @Test
    void evaluateTransaction_shouldIncreaseVelocityScoreForSixCompletedTransactions() {
        FraudEvaluationResultDto result = evaluateAt("12:00", "1000.00", 6);

        assertThat(result.riskScore()).isEqualTo(35);
        assertThat(result.reasons()).anyMatch(reason -> reason.contains("+35 pts"));
    }

    @Test
    void evaluateTransaction_shouldQueryRecentTransactionsForProvidedAccount() {
        evaluateAt("12:00", "1000.00", 0);

        verify(transactionRepository).countRecentTransactionsByAccountId(
                eq(ACCOUNT_ID), any()
        );
    }

    private FraudEvaluationResultDto evaluateAt(String time, String amount, long recentCount) {
        when(transactionRepository.countRecentTransactionsByAccountId(eq(ACCOUNT_ID), any()))
                .thenReturn(recentCount);

        LocalTime fixedTime = LocalTime.parse(time);
        try (MockedStatic<LocalTime> localTime = mockStatic(
                LocalTime.class,
                org.mockito.Answers.CALLS_REAL_METHODS
        )) {
            localTime.when(() -> LocalTime.now(IST)).thenReturn(fixedTime);
            return service.evaluateTransaction(ACCOUNT_ID, new BigDecimal(amount));
        }
    }
}
