package org.bank.bms.compliance.event;

import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AmlTransactionEventListenerTest {
    @Mock AmlOutboxEventRepository repository;

    @Test void recordTransactionForAmlMonitoring_shouldInsertPendingOutboxEntry() {
        var listener = new AmlTransactionEventListener(repository);
        UUID transactionId = UUID.randomUUID();
        when(repository.insertIfAbsent(eq(transactionId), eq("PENDING"), any(OffsetDateTime.class)))
                .thenReturn(1);
        listener.recordTransactionForAmlMonitoring(new TransactionCompletedEvent(transactionId));
        verify(repository).insertIfAbsent(eq(transactionId), eq("PENDING"), any(OffsetDateTime.class));
    }

    @Test void recordTransactionForAmlMonitoring_shouldTolerateDuplicateOutboxEntry() {
        var listener = new AmlTransactionEventListener(repository);
        UUID transactionId = UUID.randomUUID();
        when(repository.insertIfAbsent(eq(transactionId), eq("PENDING"), any(OffsetDateTime.class)))
                .thenReturn(0);
        listener.recordTransactionForAmlMonitoring(new TransactionCompletedEvent(transactionId));
        verify(repository).insertIfAbsent(eq(transactionId), eq("PENDING"), any(OffsetDateTime.class));
        verifyNoMoreInteractions(repository);
    }
}
