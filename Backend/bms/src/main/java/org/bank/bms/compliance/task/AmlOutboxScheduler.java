package org.bank.bms.compliance.task;

import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.bank.bms.compliance.service.AmlOutboxProcessorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Component
public class AmlOutboxScheduler {

    private static final Logger log =
            LoggerFactory.getLogger(AmlOutboxScheduler.class);

    private static final List<String> PROCESSABLE_STATUSES =
            List.of("PENDING", "RETRY");

    private final AmlOutboxEventRepository amlOutboxEventRepository;
    private final AmlOutboxProcessorService amlOutboxProcessorService;

    public AmlOutboxScheduler(
            AmlOutboxEventRepository amlOutboxEventRepository,
            AmlOutboxProcessorService amlOutboxProcessorService
    ) {
        this.amlOutboxEventRepository = amlOutboxEventRepository;
        this.amlOutboxProcessorService = amlOutboxProcessorService;
    }

    @Scheduled(fixedDelayString = "${bms.aml.outbox.fixed-delay-ms:60000}")
    public void processPendingAmlEvents() {

        List<AmlOutboxEvent> dueEvents =
                amlOutboxEventRepository
                        .findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                                PROCESSABLE_STATUSES,
                                OffsetDateTime.now()
                        );

        for (AmlOutboxEvent event : dueEvents) {
            UUID eventId = event.getId();

            try {
                amlOutboxProcessorService.process(eventId);
            } catch (Exception exception) {
                // A failure to claim/update one outbox row must not prevent
                // the remaining rows from being attempted in this batch.
                log.error(
                        "Could not process AML outbox event ID: {}",
                        eventId,
                        exception
                );
            }
        }
    }
}
