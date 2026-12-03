package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.StrReportStatus;

import java.time.OffsetDateTime;
import java.util.UUID;

public record StrReportResponseDto(
        UUID id,
        UUID principalOfficerReviewId,
        UUID complianceAlertId,
        UUID investigationCaseId,
        String investigationCaseReference,
        String reportReference,
        String reportDetails,
        StrReportStatus status,
        UUID preparedByUserId,
        String preparedByName,
        String preparedByEmail,
        OffsetDateTime preparedAt,
        OffsetDateTime submittedAt,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {}
