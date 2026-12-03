
package org.bank.bms.transaction.repository;

import org.bank.bms.transaction.entity.IdempotencyRecord;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class IdempotencyRecordRepositoryTest {

    @Autowired
    private IdempotencyRecordRepository idempotencyRecordRepository;

    @Autowired
    private UserRepository userRepository;

    private User user;

    @BeforeEach
    void setUp() {

        String uniqueId = UUID.randomUUID().toString();

        user = new User(
                "test-subject-" + uniqueId,
                "test-" + uniqueId + "@example.com"
        );

        user = userRepository.save(user);
    }

    @Test
    void shouldSaveAndFindRecordByUserOperationAndKey() {

        IdempotencyRecord record = new IdempotencyRecord();

        record.setUserId(user.getId());
        record.setOperationType("DEPOSIT");
        record.setIdempotencyKey("deposit-key-001");
        record.setRequestHash("sample-hash");

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        record.setCreatedAt(now);
        record.setUpdatedAt(now);

        IdempotencyRecord saved =
                idempotencyRecordRepository.save(record);

        Optional<IdempotencyRecord> result =
                idempotencyRecordRepository
                        .findByUserIdAndOperationTypeAndIdempotencyKey(
                                user.getId(),
                                "DEPOSIT",
                                "deposit-key-001"
                        );

        assertTrue(result.isPresent());
        assertEquals(saved.getId(), result.get().getId());
        assertEquals("DEPOSIT", result.get().getOperationType());
        assertEquals("deposit-key-001", result.get().getIdempotencyKey());
    }

    @Test
    void shouldReturnEmptyWhenRecordDoesNotExist() {

        Optional<IdempotencyRecord> result =
                idempotencyRecordRepository
                        .findByUserIdAndOperationTypeAndIdempotencyKey(
                                user.getId(),
                                "DEPOSIT",
                                "unknown-key"
                        );

        assertTrue(result.isEmpty());
    }

    @Test
    void shouldInsertRecordWhenItDoesNotExist() {

        int result = idempotencyRecordRepository.insertIfAbsent(
                user.getId(),
                "deposit-key-002",
                "DEPOSIT",
                "sample-hash"
        );

        assertEquals(1, result);
    }
}
