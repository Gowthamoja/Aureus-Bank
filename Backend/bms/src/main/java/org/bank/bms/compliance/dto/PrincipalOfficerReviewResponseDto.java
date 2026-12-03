package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.PrincipalOfficerDecision;

import java.time.OffsetDateTime;
import java.util.UUID;

public record PrincipalOfficerReviewResponseDto(

        UUID id,

        UUID complianceAlertId,

        UUID principalOfficerUserId,

        String principalOfficerName,

        PrincipalOfficerDecision decision,

        String decisionNotes,

        OffsetDateTime reviewedAt

) {}
