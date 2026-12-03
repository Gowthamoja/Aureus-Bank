package org.bank.bms.transaction.repository;

import org.bank.bms.transaction.entity.IdempotencyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface IdempotencyRecordRepository
        extends JpaRepository<IdempotencyRecord, UUID> {

    Optional<IdempotencyRecord>
    findByUserIdAndOperationTypeAndIdempotencyKey(
            UUID userId,
            String operationType,
            String idempotencyKey
    );

    // Find idempotency record by transaction UUID for fraud review status updates
    Optional<IdempotencyRecord> findByTransactionId(UUID transactionId);

    @Modifying
    @Query(value = """
            INSERT INTO idempotency_records (
                id,
                user_id,
                idempotency_key,
                operation_type,
                request_hash,
                status,
                created_at,
                updated_at
            )
            VALUES (
                gen_random_uuid(),
                :userId,
                :idempotencyKey,
                :operationType,
                :requestHash,
                'PROCESSING',
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            ON CONFLICT (
                user_id,
                operation_type,
                idempotency_key
            )
            DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("userId") UUID userId,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("operationType") String operationType,
            @Param("requestHash") String requestHash
    );
}