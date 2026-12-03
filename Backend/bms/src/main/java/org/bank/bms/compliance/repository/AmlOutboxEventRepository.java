package org.bank.bms.compliance.repository;

import jakarta.persistence.LockModeType;
import org.bank.bms.compliance.entity.AmlOutboxEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AmlOutboxEventRepository
        extends JpaRepository<AmlOutboxEvent, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO aml_event_outbox (
                id,
                transaction_id,
                status,
                attempt_count,
                next_attempt_at,
                created_at
            )
            VALUES (
                gen_random_uuid(),
                :transactionId,
                :status,
                0,
                :nextAttemptAt,
                CURRENT_TIMESTAMP
            )
            ON CONFLICT (transaction_id) DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("transactionId") UUID transactionId,
            @Param("status") String status,
            @Param("nextAttemptAt") OffsetDateTime nextAttemptAt
    );

    List<AmlOutboxEvent>
    findTop100ByStatusInAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            List<String> statuses,
            OffsetDateTime now
    );

    Page<AmlOutboxEvent> findByStatusOrderByCreatedAtDesc(
            String status,
            Pageable pageable
    );

    long countByStatus(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT event
            FROM AmlOutboxEvent event
            WHERE event.id = :eventId
            """)
    Optional<AmlOutboxEvent> findByIdForUpdate(
            @Param("eventId") UUID eventId
    );
}
