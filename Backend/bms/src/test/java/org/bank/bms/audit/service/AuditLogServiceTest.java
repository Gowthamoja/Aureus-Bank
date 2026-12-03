package org.bank.bms.audit.service;

import org.bank.bms.audit.dto.AuditLogResponseDto;
import org.bank.bms.audit.entity.AuditLog;
import org.bank.bms.audit.repository.AuditLogRepository;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuditLogServiceTest {

    @Mock private AuditLogRepository auditLogRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private AuditLogService auditLogService;

    private User actor;
    private UUID actorId;
    private UUID entityId;

    @BeforeEach
    void setUp() {
        actorId = UUID.randomUUID();
        entityId = UUID.randomUUID();
        actor = new User("keycloak-admin", "admin@bank.test");
        actor.setId(actorId);
        actor.setRole("ADMIN");
    }

    @Test
    void logAction_shouldPersistAllAuditDetails() {
        when(userRepository.findByKeycloakSubject("keycloak-admin"))
                .thenReturn(Optional.of(actor));

        auditLogService.logAction("keycloak-admin", "ACCOUNT_CREATED",
                "ACCOUNT", entityId, "Account created", "192.0.2.10");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        AuditLog saved = captor.getValue();
        assertThat(saved.getActor()).isSameAs(actor);
        assertThat(saved.getActorRole()).isEqualTo("ADMIN");
        assertThat(saved.getAction()).isEqualTo("ACCOUNT_CREATED");
        assertThat(saved.getEntityType()).isEqualTo("ACCOUNT");
        assertThat(saved.getEntityId()).isEqualTo(entityId);
        assertThat(saved.getDescription()).isEqualTo("Account created");
        assertThat(saved.getIpAddress()).isEqualTo("192.0.2.10");
    }

    @Test
    void logAction_shouldNotPersistWhenActorDoesNotExist() {
        when(userRepository.findByKeycloakSubject("unknown"))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> auditLogService.logAction("unknown", "LOGIN",
                "USER", entityId, "Login", "127.0.0.1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User not found for audit logging");

        verify(auditLogRepository, never()).save(any(AuditLog.class));
    }

    @Test
    void getAuditLogs_shouldRejectNegativePage() {
        assertThatThrownBy(() -> getLogs(null, null, null, null, null, null, -1, 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Page number cannot be negative");
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void getAuditLogs_shouldRejectZeroPageSize() {
        assertThatThrownBy(() -> getLogs(null, null, null, null, null, null, 0, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Page size must be between 1 and 100");
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void getAuditLogs_shouldRejectPageSizeAboveMaximum() {
        assertThatThrownBy(() -> getLogs(null, null, null, null, null, null, 0, 101))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Page size must be between 1 and 100");
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void getAuditLogs_shouldAcceptMaximumPageSize() {
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        Page<AuditLogResponseDto> result = getLogs(null, null, null, null, null, null, 0, 100);

        assertThat(result).isEmpty();
        verify(auditLogRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void getAuditLogs_shouldRejectStartDateAfterEndDate() {
        OffsetDateTime start = OffsetDateTime.parse("2026-11-17T12:00:00+05:30");
        OffsetDateTime end = start.minusDays(1);

        assertThatThrownBy(() -> getLogs(null, null, null, null, start, end, 0, 20))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Start date cannot be after end date");
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void getAuditLogs_shouldAllowEqualStartAndEndDates() {
        OffsetDateTime date = OffsetDateTime.parse("2026-11-17T12:00:00+05:30");
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        assertThat(getLogs(null, null, null, null, date, date, 0, 20)).isEmpty();
        verify(auditLogRepository).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    void getAuditLogs_shouldMapActorAndAuditFieldsToResponse() {
        AuditLog log = new AuditLog();
        log.setId(UUID.randomUUID());
        log.setActor(actor);
        log.setActorRole("ADMIN");
        log.setAction("ACCOUNT_CREATED");
        log.setEntityType("ACCOUNT");
        log.setEntityId(entityId);
        log.setDescription("Created account");
        log.setIpAddress("192.0.2.20");
        OffsetDateTime createdAt = OffsetDateTime.parse("2026-11-17T10:15:30+05:30");
        log.setCreatedAt(createdAt);
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(log)));

        Page<AuditLogResponseDto> result = getLogs("account_created", actorId,
                "account", entityId, null, null, 0, 20);

        assertThat(result.getTotalElements()).isEqualTo(1);
        AuditLogResponseDto dto = result.getContent().getFirst();
        assertThat(dto.actorUserId()).isEqualTo(actorId);
        assertThat(dto.actorEmail()).isEqualTo("admin@bank.test");
        assertThat(dto.actorRole()).isEqualTo("ADMIN");
        assertThat(dto.action()).isEqualTo("ACCOUNT_CREATED");
        assertThat(dto.entityType()).isEqualTo("ACCOUNT");
        assertThat(dto.entityId()).isEqualTo(entityId);
        assertThat(dto.description()).isEqualTo("Created account");
        assertThat(dto.ipAddress()).isEqualTo("192.0.2.20");
        assertThat(dto.createdAt()).isEqualTo(createdAt);
    }

    @Test
    void getAuditLogs_shouldReturnNullActorFieldsForSystemAuditEntry() {
        AuditLog log = new AuditLog();
        log.setId(UUID.randomUUID());
        log.setActor(null);
        log.setActorRole("SYSTEM");
        log.setAction("SCHEDULE_EXECUTED");
        log.setEntityType("BATCH");
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(log)));

        AuditLogResponseDto dto = getLogs(null, null, null, null, null, null, 0, 20)
                .getContent().getFirst();

        assertThat(dto.actorUserId()).isNull();
        assertThat(dto.actorEmail()).isNull();
        assertThat(dto.actorRole()).isEqualTo("SYSTEM");
    }

    @Test
    void getAuditLogs_shouldUseRequestedPageAndStableDescendingSort() {
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        getLogs("LOGIN", actorId, "USER", entityId,
                null, null, 2, 25);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(auditLogRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Pageable pageable = pageableCaptor.getValue();
        assertThat(pageable.getPageNumber()).isEqualTo(2);
        assertThat(pageable.getPageSize()).isEqualTo(25);
        assertThat(pageable.getSort().getOrderFor("createdAt").getDirection())
                .isEqualTo(Sort.Direction.DESC);
        assertThat(pageable.getSort().getOrderFor("id").getDirection())
                .isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void getAuditLogs_shouldReturnEmptyPageWhenRepositoryHasNoMatches() {
        when(auditLogRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(Page.empty());

        Page<AuditLogResponseDto> result = getLogs("NO_MATCH", null,
                null, null, null, null, 0, 20);

        assertThat(result).isEmpty();
        assertThat(result.getTotalElements()).isZero();
    }

    private Page<AuditLogResponseDto> getLogs(
            String action, UUID actorUserId, String entityType, UUID entityId,
            OffsetDateTime startDate, OffsetDateTime endDate, int page, int size) {
        return auditLogService.getAuditLogs(action, actorUserId, entityType,
                entityId, startDate, endDate, page, size);
    }
}
