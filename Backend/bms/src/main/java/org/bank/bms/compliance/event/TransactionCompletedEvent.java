package org.bank.bms.compliance.event;

import java.util.UUID;

public record TransactionCompletedEvent(UUID transactionId) {
}
