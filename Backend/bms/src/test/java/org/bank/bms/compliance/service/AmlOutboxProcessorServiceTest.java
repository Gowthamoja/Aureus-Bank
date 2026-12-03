package org.bank.bms.compliance.service;

import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AmlOutboxProcessorServiceTest {
    @Mock AmlOutboxEventRepository repository;
    @Mock AmlMonitoringService monitoringService;
    private AmlOutboxProcessorService service;
    private UUID id;
    private AmlOutboxEvent event;

    @BeforeEach void setUp() {
        service = new AmlOutboxProcessorService(repository, monitoringService);
        id = UUID.randomUUID();
        event = new AmlOutboxEvent();
        event.setId(id);
        event.setTransactionId(UUID.randomUUID());
        event.setStatus("PENDING");
        event.setAttemptCount(0);
        event.setNextAttemptAt(OffsetDateTime.now().minusMinutes(1));
    }

    @Test void process_shouldReturnWhenEventDoesNotExist() {
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.empty());
        service.process(id);
        verifyNoInteractions(monitoringService);
    }

    @Test void process_shouldMarkDuePendingEventAsProcessed() {
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        service.process(id);
        assertThat(event.getStatus()).isEqualTo("PROCESSED");
        assertThat(event.getProcessedAt()).isNotNull();
        assertThat(event.getLastError()).isNull();
        verify(monitoringService).evaluateCompletedTransaction(event.getTransactionId());
    }

    @Test void process_shouldSkipEventWithUnsupportedStatus() {
        event.setStatus("FAILED");
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        service.process(id);
        verifyNoInteractions(monitoringService);
        assertThat(event.getStatus()).isEqualTo("FAILED");
    }

    @Test void process_shouldSkipEventWhoseRetryTimeIsInFuture() {
        event.setStatus("RETRY");
        event.setNextAttemptAt(OffsetDateTime.now().plusHours(1));
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        service.process(id);
        verifyNoInteractions(monitoringService);
        assertThat(event.getStatus()).isEqualTo("RETRY");
    }

    @Test void process_shouldScheduleRetryAndIncreaseAttemptCountOnFailure() {
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        doThrow(new IllegalStateException("temporary failure"))
                .when(monitoringService).evaluateCompletedTransaction(event.getTransactionId());
        service.process(id);
        assertThat(event.getStatus()).isEqualTo("RETRY");
        assertThat(event.getAttemptCount()).isEqualTo(1);
        assertThat(event.getLastError()).isEqualTo("temporary failure");
        assertThat(event.getNextAttemptAt()).isAfter(OffsetDateTime.now());
    }

    @Test void process_shouldMarkEventFailedAtMaximumAttempts() {
        event.setAttemptCount(9);
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        doThrow(new IllegalArgumentException("permanent failure"))
                .when(monitoringService).evaluateCompletedTransaction(event.getTransactionId());
        service.process(id);
        assertThat(event.getStatus()).isEqualTo("FAILED");
        assertThat(event.getAttemptCount()).isEqualTo(10);
        assertThat(event.getLastError()).isEqualTo("permanent failure");
    }

    @Test void process_shouldUseExceptionTypeWhenFailureHasNoMessage() {
        when(repository.findByIdForUpdate(id)).thenReturn(Optional.of(event));
        doThrow(new IllegalStateException())
                .when(monitoringService).evaluateCompletedTransaction(event.getTransactionId());
        service.process(id);
        assertThat(event.getLastError()).isEqualTo("IllegalStateException");
    }
}
