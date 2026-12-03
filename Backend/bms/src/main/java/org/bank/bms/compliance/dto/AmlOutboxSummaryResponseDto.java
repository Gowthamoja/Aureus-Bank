package org.bank.bms.compliance.dto;

public record AmlOutboxSummaryResponseDto(
        long pendingEvents,
        long retryingEvents,
        long failedEvents,
        long processedEvents
) {
}
