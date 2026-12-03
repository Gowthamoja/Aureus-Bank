package org.bank.bms.fraud.dto;

import org.bank.bms.transaction.entity.TransactionType;

import java.util.UUID;

/**
 * Sensitive, on-demand details used by authorized bank staff during a fraud
 * investigation. Contact information is deliberately excluded from the queue
 * response and returned only by the investigation-details endpoint.
 */
public record FraudInvestigationDetailsDto(
        UUID transactionId,
        TransactionType transactionType,
        String sourceAccountNumber,
        String sourceAccountHolderName,
        String sourceAccountHolderPhone,
        String sourceAccountHolderEmail
) {
}
