
package org.bank.bms.fraud.service;

import org.bank.bms.fraud.dto.FraudEvaluationResultDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class FraudDetectionService {

    private final TransactionRepository transactionRepository;

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    public FraudDetectionService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    public FraudEvaluationResultDto evaluateTransaction(
            UUID accountId,
            BigDecimal amount
    ) {
        int score = 0;
        List<String> reasons = new ArrayList<>();

        // 1. High-value transaction checks
        if (amount.compareTo(new BigDecimal("1000000")) > 0) {
            score += 85;
            reasons.add(
                    "Ultra high-value transaction exceeds ₹10,00,000 (+85 pts)"
            );

        } else if (amount.compareTo(new BigDecimal("500000")) > 0) {
            score += 65;
            reasons.add(
                    "Critical high-value transaction exceeds ₹5,00,000 (+65 pts)"
            );

        } else if (amount.compareTo(new BigDecimal("100000")) > 0) {
            score += 35;
            reasons.add(
                    "High-value transaction exceeds ₹1,00,000 (+35 pts)"
            );

        } else if (amount.compareTo(new BigDecimal("50000")) > 0) {
            score += 15;
            reasons.add(
                    "Transaction amount exceeds ₹50,000 (+15 pts)"
            );
        }

        // 2. Transaction velocity check
        // Checks transactions in the last 10 minutes.
        OffsetDateTime tenMinutesAgo =
                OffsetDateTime.now(IST_ZONE).minusMinutes(10);

        long recentTxCount =
                transactionRepository.countRecentTransactionsByAccountId(
                        accountId,
                        tenMinutesAgo
                );

        if (recentTxCount >= 6) {
            score += 35;
            reasons.add("Very high transaction velocity: " + recentTxCount
                    + " completed transactions in the last 10 minutes (+35 pts)");
        } else if (recentTxCount >= 4) {
            score += 25;
            reasons.add("High transaction velocity: " + recentTxCount
                    + " completed transactions in the last 10 minutes (+25 pts)");
        } else if (recentTxCount >= 2) {
            score += 15;
            reasons.add("Elevated transaction velocity: " + recentTxCount
                    + " completed transactions in the last 10 minutes (+15 pts)");
        }

        // 3. Off-hours transaction check (2 AM to 5 AM IST)
        LocalTime nowTime = LocalTime.now(IST_ZONE);

        if (!nowTime.isBefore(LocalTime.of(2, 0))
                && nowTime.isBefore(LocalTime.of(5, 0))) {

            score += 20;
            reasons.add(
                    "Off-hours transaction window between "
                            + "2:00 AM and 5:00 AM IST (+20 pts)"
            );
        }

        // 4. Determine fraud status from the total risk score
        FraudStatus status;

        // High numerical risk is routed to staff review. Automatic BLOCK is
        // reserved for explicit hard-block rules, not the additive score alone.
        if (score >= 61) {
            status = FraudStatus.HOLD;

        } else if (score >= 31) {
            status = FraudStatus.REVIEW;

        } else {
            status = FraudStatus.PASS;
        }

        return new FraudEvaluationResultDto(score, status, reasons);
    }
}
