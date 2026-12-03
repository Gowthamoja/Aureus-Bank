
package org.bank.bms.auth.repository;

import org.bank.bms.auth.entity.PendingRegistration;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface PendingRegistrationRepository
        extends JpaRepository<PendingRegistration, UUID> {

    Optional<PendingRegistration> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PendingRegistration p WHERE p.email = :email")
    Optional<PendingRegistration> findByEmailForUpdate(
            @Param("email") String email
    );

    void deleteByEmail(String email);

    // Deletes all pending records where expiresAt is before the current time
    void deleteByExpiresAtBefore(OffsetDateTime now);
}
