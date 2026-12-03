package org.bank.bms.kyc.dto;

import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class KycSubmissionResponseDtoTest {

    @Test
    void shouldCreateResponseDtoWithAllFields() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        OffsetDateTime submittedAt =
                OffsetDateTime.parse("2026-10-24T10:00:00Z");

        OffsetDateTime updatedAt =
                OffsetDateTime.parse("2026-10-24T11:00:00Z");

        KycSubmissionResponseDto dto = new KycSubmissionResponseDto(
                id,
                customerId,
                "PASSPORT",
                "P1234567",
                "PENDING",
                submittedAt,
                updatedAt
        );

        assertThat(dto.id()).isEqualTo(id);
        assertThat(dto.customerId()).isEqualTo(customerId);
        assertThat(dto.documentType()).isEqualTo("PASSPORT");
        assertThat(dto.documentNumber()).isEqualTo("P1234567");
        assertThat(dto.status()).isEqualTo("PENDING");
        assertThat(dto.submittedAt()).isEqualTo(submittedAt);
        assertThat(dto.updatedAt()).isEqualTo(updatedAt);
    }

    @Test
    void shouldAllowNullOptionalFields() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        KycSubmissionResponseDto dto = new KycSubmissionResponseDto(
                id,
                customerId,
                "VOTER_ID",
                "V1234567",
                "PENDING",
                null,
                null
        );

        assertThat(dto.id()).isEqualTo(id);
        assertThat(dto.customerId()).isEqualTo(customerId);
        assertThat(dto.submittedAt()).isNull();
        assertThat(dto.updatedAt()).isNull();
    }

    @Test
    void shouldSupportEqualityForMatchingFieldValues() {
        UUID id = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        OffsetDateTime timestamp =
                OffsetDateTime.parse("2026-10-24T10:00:00Z");

        KycSubmissionResponseDto first = new KycSubmissionResponseDto(
                id, customerId, "PASSPORT", "P1234567",
                "PENDING", timestamp, timestamp
        );

        KycSubmissionResponseDto second = new KycSubmissionResponseDto(
                id, customerId, "PASSPORT", "P1234567",
                "PENDING", timestamp, timestamp
        );

        assertThat(first).isEqualTo(second);
        assertThat(first.hashCode()).isEqualTo(second.hashCode());
    }
}