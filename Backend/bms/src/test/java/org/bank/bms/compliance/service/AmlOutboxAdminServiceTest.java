package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AmlOutboxAdminServiceTest {
    @Mock AmlOutboxEventRepository repository;
    @Mock AuditLogService auditLogService;
    private AmlOutboxAdminService service;
    private UUID eventId;
    private AmlOutboxEvent event;
    private User admin;

    @BeforeEach void setUp() {
        service = new AmlOutboxAdminService(repository, auditLogService);
        eventId = UUID.randomUUID();
        event = new AmlOutboxEvent();
        event.setId(eventId);
        event.setTransactionId(UUID.randomUUID());
        event.setStatus("FAILED");
        event.setAttemptCount(10);
        event.setNextAttemptAt(OffsetDateTime.now().minusHours(1));
        event.setLastError("failure");
        admin = new User("admin-subject", "admin@example.com");
        admin.setId(UUID.randomUUID());
    }

    @Test void getSummary_shouldReturnCountsForEveryOutboxStatus() {
        when(repository.countByStatus("PENDING")).thenReturn(2L);
        when(repository.countByStatus("RETRY")).thenReturn(3L);
        when(repository.countByStatus("FAILED")).thenReturn(4L);
        when(repository.countByStatus("PROCESSED")).thenReturn(5L);
        var result = service.getSummary();
        assertThat(result.pendingEvents()).isEqualTo(2);
        assertThat(result.retryingEvents()).isEqualTo(3);
        assertThat(result.failedEvents()).isEqualTo(4);
        assertThat(result.processedEvents()).isEqualTo(5);
    }

    @Test void getFailedEvents_shouldMapRepositoryPageToResponseDtos() {
        var pageable = PageRequest.of(0, 10);
        when(repository.findByStatusOrderByCreatedAtDesc("FAILED", pageable))
                .thenReturn(new PageImpl<>(List.of(event), pageable, 1));
        var result = service.getFailedEvents(pageable);
        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).id()).isEqualTo(eventId);
        assertThat(result.getContent().get(0).status()).isEqualTo("FAILED");
    }

    @Test void retryFailedEvent_shouldResetFailureFieldsAndAuditAction() {
        when(repository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
        when(repository.save(event)).thenReturn(event);
        var result = service.retryFailedEvent(eventId, admin, "127.0.0.1");
        assertThat(event.getStatus()).isEqualTo("RETRY");
        assertThat(event.getAttemptCount()).isZero();
        assertThat(event.getNextAttemptAt()).isAfter(OffsetDateTime.now().minusSeconds(2));
        assertThat(event.getLastError()).isNull();
        assertThat(event.getProcessedAt()).isNull();
        assertThat(result.id()).isEqualTo(eventId);
        verify(auditLogService).logAction(eq("admin-subject"), eq("AML_OUTBOX_MANUAL_RETRY"),
                eq("AML_OUTBOX_EVENT"), eq(eventId), contains("manually requeued"), eq("127.0.0.1"));
    }

    @Test void retryFailedEvent_shouldRejectNonFailedEvent() {
        event.setStatus("RETRY");
        when(repository.findByIdForUpdate(eventId)).thenReturn(Optional.of(event));
        assertThatThrownBy(() -> service.retryFailedEvent(eventId, admin, "ip"))
                .isInstanceOf(IllegalStateException.class);
        verify(repository, never()).save(any());
        verifyNoInteractions(auditLogService);
    }

    @Test void retryFailedEvent_shouldThrowWhenEventIsMissing() {
        when(repository.findByIdForUpdate(eventId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.retryFailedEvent(eventId, admin, "ip"))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
