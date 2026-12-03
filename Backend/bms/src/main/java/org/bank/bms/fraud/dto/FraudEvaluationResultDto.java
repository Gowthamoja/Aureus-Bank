package org.bank.bms.fraud.dto;

import org.bank.bms.fraud.entity.FraudStatus;
import java.util.List;

/**
 * DTO carrying the evaluated risk score, status, and triggered rule reasons.
 */
public record FraudEvaluationResultDto(
        int riskScore,
        FraudStatus status,
        List<String> reasons
) {
    public boolean isBlocked() {
        return status == FraudStatus.BLOCK;
    }

    public boolean requiresReview() {
        return status == FraudStatus.HOLD || status == FraudStatus.REVIEW;
    }
}