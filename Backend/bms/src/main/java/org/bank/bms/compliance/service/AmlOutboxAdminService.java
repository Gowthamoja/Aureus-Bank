package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.AmlOutboxEventResponseDto;
import org.bank.bms.compliance.dto.AmlOutboxSummaryResponseDto;
import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.bank.bms.compliance.repository.AmlOutboxEventRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class AmlOutboxAdminService {

    private static final String PENDING = "PENDING";
    private static final String RETRY = "RETRY";
    private static final String FAILED = "FAILED";
    private static final String PROCESSED = "PROCESSED";

    private final AmlOutboxEventRepository amlOutboxEventRepository;
    private final AuditLogService auditLogService;

    public AmlOutboxAdminService(
            AmlOutboxEventRepository amlOutboxEventRepository,
            AuditLogService auditLogService
    ) {
        this.amlOutboxEventRepository = amlOutboxEventRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public AmlOutboxSummaryResponseDto getSummary() {

        return new AmlOutboxSummaryResponseDto(
                amlOutboxEventRepository.countByStatus(PENDING),
                amlOutboxEventRepository.countByStatus(RETRY),
                amlOutboxEventRepository.countByStatus(FAILED),
                amlOutboxEventRepository.countByStatus(PROCESSED)
        );
    }

    @Transactional(readOnly = true)
    public Page<AmlOutboxEventResponseDto> getFailedEvents(Pageable pageable) {

        return amlOutboxEventRepository
                .findByStatusOrderByCreatedAtDesc(FAILED, pageable)
                .map(this::toResponseDto);
    }

    @Transactional
    public AmlOutboxEventResponseDto retryFailedEvent(
            UUID eventId,
            User admin,
            String ipAddress
    ) {

        AmlOutboxEvent event = amlOutboxEventRepository
                .findByIdForUpdate(eventId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "AML outbox event not found"
                ));

        if (!FAILED.equals(event.getStatus())) {
            throw new IllegalStateException(
                    "Only permanently failed AML events can be retried manually"
            );
        }

        event.setStatus(RETRY);
        event.setAttemptCount(0);
        event.setNextAttemptAt(OffsetDateTime.now());
        event.setLastError(null);
        event.setProcessedAt(null);

        AmlOutboxEvent savedEvent =
                amlOutboxEventRepository.save(event);

        auditLogService.logAction(
                admin.getKeycloakSubject(),
                "AML_OUTBOX_MANUAL_RETRY",
                "AML_OUTBOX_EVENT",
                savedEvent.getId(),
                "Administrator manually requeued AML monitoring for transaction "
                        + savedEvent.getTransactionId(),
                ipAddress
        );

        return toResponseDto(savedEvent);
    }

    private AmlOutboxEventResponseDto toResponseDto(AmlOutboxEvent event) {

        return new AmlOutboxEventResponseDto(
                event.getId(),
                event.getTransactionId(),
                event.getStatus(),
                event.getAttemptCount(),
                event.getNextAttemptAt(),
                event.getLastError(),
                event.getCreatedAt(),
                event.getProcessedAt()
        );
    }
}
