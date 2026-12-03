package org.bank.bms.compliance.task;

import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.bank.bms.compliance.service.AmlOutboxProcessorService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AmlOutboxSchedulerTest {
    @Mock AmlOutboxEventRepository repository;
    @Mock AmlOutboxProcessorService processor;

    private AmlOutboxEvent event(UUID id) {
        AmlOutboxEvent event = new AmlOutboxEvent();
        event.setId(id);
        return event;
    }

    @Test void processPendingAmlEvents_shouldProcessEveryDueEvent() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(repository.findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                eq(List.of("PENDING", "RETRY")), any(OffsetDateTime.class)))
                .thenReturn(List.of(event(first), event(second)));
        new AmlOutboxScheduler(repository, processor).processPendingAmlEvents();
        verify(processor).process(first);
        verify(processor).process(second);
    }

    @Test void processPendingAmlEvents_shouldContinueAfterOneEventThrows() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        when(repository.findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                eq(List.of("PENDING", "RETRY")), any(OffsetDateTime.class)))
                .thenReturn(List.of(event(first), event(second)));
        doThrow(new IllegalStateException("processing error")).when(processor).process(first);
        new AmlOutboxScheduler(repository, processor).processPendingAmlEvents();
        verify(processor).process(first);
        verify(processor).process(second);
    }

    @Test void processPendingAmlEvents_shouldDoNothingWhenNoEventsAreDue() {
        when(repository.findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
                eq(List.of("PENDING", "RETRY")), any(OffsetDateTime.class)))
                .thenReturn(List.of());
        new AmlOutboxScheduler(repository, processor).processPendingAmlEvents();
        verifyNoInteractions(processor);
    }
}
