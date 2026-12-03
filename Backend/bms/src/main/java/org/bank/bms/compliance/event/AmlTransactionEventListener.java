package org.bank.bms.compliance.event;

import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.OffsetDateTime;

@Component
public class AmlTransactionEventListener {

    private static final Logger log =
            LoggerFactory.getLogger(AmlTransactionEventListener.class);

    private static final String PENDING = "PENDING";

    private final AmlOutboxEventRepository amlOutboxEventRepository;

    public AmlTransactionEventListener(
            AmlOutboxEventRepository amlOutboxEventRepository
    ) {
        this.amlOutboxEventRepository = amlOutboxEventRepository;
    }

    // Persist the AML work item in the same database transaction as the
    // financial transaction. If this insert fails, the financial transaction
    // must not commit without its corresponding AML work item.
    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void recordTransactionForAmlMonitoring(
            TransactionCompletedEvent event
    ) {
        int inserted = amlOutboxEventRepository.insertIfAbsent(
                event.transactionId(),
                PENDING,
                OffsetDateTime.now()
        );

        if (inserted == 0) {
            log.debug(
                    "AML outbox entry already exists for transaction ID: {}",
                    event.transactionId()
            );
        }
    }
}
