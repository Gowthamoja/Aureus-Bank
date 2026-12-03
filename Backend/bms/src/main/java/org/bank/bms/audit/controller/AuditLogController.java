package org.bank.bms.audit.controller;

import org.bank.bms.audit.dto.AuditLogResponseDto;
import org.bank.bms.audit.service.AuditLogService;

import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditLogController {

    private final AuditLogService auditLogService;

    public AuditLogController(AuditLogService auditLogService) {
        this.auditLogService = auditLogService;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Page<AuditLogResponseDto> getAuditLogs(

            @RequestParam(required = false)
            String action,

            @RequestParam(required = false)
            UUID actorUserId,

            @RequestParam(required = false)
            String entityType,

            @RequestParam(required = false)
            UUID entityId,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime startDate,

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
            OffsetDateTime endDate,

            @RequestParam(defaultValue = "0")
            int page,

            @RequestParam(defaultValue = "20")
            int size
    ) {

        return auditLogService.getAuditLogs(
                action,
                actorUserId,
                entityType,
                entityId,
                startDate,
                endDate,
                page,
                size
        );
    }
}