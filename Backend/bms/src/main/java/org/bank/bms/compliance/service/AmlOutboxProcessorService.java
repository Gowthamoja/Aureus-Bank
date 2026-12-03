package org.bank.bms.compliance.service;

import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class AmlOutboxProcessorService {

    private static final Logger log =
            LoggerFactory.getLogger(AmlOutboxProcessorService.class);

    private static final String PENDING = "PENDING";
    private static final String RETRY = "RETRY";
    private static final String PROCESSED = "PROCESSED";
    private static final String FAILED = "FAILED";

    private static final int MAX_ATTEMPTS = 10;

    private final AmlOutboxEventRepository amlOutboxEventRepository;
    private final AmlMonitoringService amlMonitoringService;

    public AmlOutboxProcessorService(
            AmlOutboxEventRepository amlOutboxEventRepository,
            AmlMonitoringService amlMonitoringService
    ) {
        this.amlOutboxEventRepository = amlOutboxEventRepository;
        this.amlMonitoringService = amlMonitoringService;
    }

    @Transactional
    public void process(UUID eventId) {

        Optional<AmlOutboxEvent> optionalEvent =
                amlOutboxEventRepository.findByIdForUpdate(eventId);

        if (optionalEvent.isEmpty()) {
            return;
        }

        AmlOutboxEvent event = optionalEvent.get();

        if (!PENDING.equals(event.getStatus())
                && !RETRY.equals(event.getStatus())) {
            return;
        }

        OffsetDateTime now = OffsetDateTime.now();

        if (event.getNextAttemptAt().isAfter(now)) {
            return;
        }

        try {
            // This service uses REQUIRES_NEW, so AML evaluation commits or
            // rolls back independently of the outbox status update.
            amlMonitoringService.evaluateCompletedTransaction(
                    event.getTransactionId()
            );

            event.setStatus(PROCESSED);
            event.setProcessedAt(OffsetDateTime.now());
            event.setLastError(null);

            log.info(
                    "AML monitoring completed for transaction ID: {}",
                    event.getTransactionId()
            );

        } catch (Exception exception) {
            recordFailure(event, exception);
        }
    }

    private void recordFailure(
            AmlOutboxEvent event,
            Exception exception
    ) {
        int attempts = event.getAttemptCount() + 1;
        event.setAttemptCount(attempts);

        String errorMessage = exception.getMessage();
        if (errorMessage == null || errorMessage.isBlank()) {
            errorMessage = exception.getClass().getSimpleName();
        }
        event.setLastError(errorMessage);

        if (attempts >= MAX_ATTEMPTS) {
            event.setStatus(FAILED);
            log.error(
                    "AML monitoring permanently failed after {} attempts for transaction ID: {}",
                    attempts,
                    event.getTransactionId(),
                    exception
            );
            return;
        }

        long retryDelayMinutes =
                Math.min(60L, 1L << Math.min(attempts - 1, 6));

        event.setStatus(RETRY);
        event.setNextAttemptAt(
                OffsetDateTime.now().plusMinutes(retryDelayMinutes)
        );

        log.error(
                "AML monitoring attempt {} failed for transaction ID: {}. Retry scheduled in {} minute(s).",
                attempts,
                event.getTransactionId(),
                retryDelayMinutes,
                exception
        );
    }
}
