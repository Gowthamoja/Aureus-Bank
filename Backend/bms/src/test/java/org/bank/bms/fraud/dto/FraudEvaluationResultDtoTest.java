package org.bank.bms.fraud.dto;

import org.bank.bms.fraud.entity.FraudStatus;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FraudEvaluationResultDtoTest {

    @Test
    void isBlocked_shouldReturnTrueOnlyForBlockStatus() {
        assertThat(new FraudEvaluationResultDto(101, FraudStatus.BLOCK, List.of()).isBlocked())
                .isTrue();
        assertThat(new FraudEvaluationResultDto(60, FraudStatus.REVIEW, List.of()).isBlocked())
                .isFalse();
    }

    @Test
    void requiresReview_shouldReturnTrueForHoldAndReview() {
        assertThat(new FraudEvaluationResultDto(35, FraudStatus.REVIEW, List.of()).requiresReview())
                .isTrue();
        assertThat(new FraudEvaluationResultDto(65, FraudStatus.HOLD, List.of()).requiresReview())
                .isTrue();
    }

    @Test
    void requiresReview_shouldReturnFalseForPassAndBlock() {
        assertThat(new FraudEvaluationResultDto(10, FraudStatus.PASS, List.of()).requiresReview())
                .isFalse();
        assertThat(new FraudEvaluationResultDto(110, FraudStatus.BLOCK, List.of()).requiresReview())
                .isFalse();
    }
}
