
package org.bank.bms.audit.service;

import org.bank.bms.audit.entity.AuditLog;
import org.bank.bms.audit.repository.AuditLogRepository;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.audit.dto.AuditLogResponseDto;
import org.bank.bms.audit.specification.AuditLogSpecification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.OffsetDateTime;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;

    @Transactional
    public void logAction(
            String keycloakSubject,
            String action,
            String entityType,
            UUID entityId,
            String description,
            String ipAddress
    ) {

        User actor = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "User not found for audit logging"
                        )
                );

        AuditLog auditLog = new AuditLog();

        auditLog.setActor(actor);
        auditLog.setActorRole(actor.getRole());
        auditLog.setAction(action);
        auditLog.setEntityType(entityType);
        auditLog.setEntityId(entityId);
        auditLog.setDescription(description);
        auditLog.setIpAddress(ipAddress);

        auditLogRepository.save(auditLog);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponseDto> getAuditLogs(
            String action,
            UUID actorUserId,
            String entityType,
            UUID entityId,
            OffsetDateTime startDate,
            OffsetDateTime endDate,
            int page,
            int size
    ) {

        if (page < 0) {
            throw new IllegalArgumentException(
                    "Page number cannot be negative"
            );
        }

        if (size < 1 || size > 100) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and 100"
            );
        }

        if (startDate != null && endDate != null
                && startDate.isAfter(endDate)) {
            throw new IllegalArgumentException(
                    "Start date cannot be after end date"
            );
        }

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        return auditLogRepository.findAll(
                        AuditLogSpecification.filterBy(
                                action,
                                actorUserId,
                                entityType,
                                entityId,
                                startDate,
                                endDate
                        ),
                        pageable
                )
                .map(auditLog -> new AuditLogResponseDto(
                        auditLog.getId(),
                        auditLog.getActor() != null
                                ? auditLog.getActor().getId()
                                : null,
                        auditLog.getActor() != null
                                ? auditLog.getActor().getEmail()
                                : null,
                        auditLog.getActorRole(),
                        auditLog.getAction(),
                        auditLog.getEntityType(),
                        auditLog.getEntityId(),
                        auditLog.getDescription(),
                        auditLog.getIpAddress(),
                        auditLog.getCreatedAt()
                ));
    }

}
