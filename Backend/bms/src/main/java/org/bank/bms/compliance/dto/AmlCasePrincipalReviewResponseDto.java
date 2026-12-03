package org.bank.bms.compliance.dto;

import org.bank.bms.compliance.entity.PrincipalOfficerDecision;

import java.time.OffsetDateTime;
import java.util.UUID;

public record AmlCasePrincipalReviewResponseDto(
        UUID id,
        UUID investigationCaseId,
        UUID principalOfficerUserId,
        String principalOfficerEmail,
        PrincipalOfficerDecision decision,
        String decisionNotes,
        OffsetDateTime reviewedAt
) {
}
