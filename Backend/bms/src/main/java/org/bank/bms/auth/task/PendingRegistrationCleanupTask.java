package org.bank.bms.auth.task;

import org.bank.bms.auth.repository.PendingRegistrationRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;

@Component
public class PendingRegistrationCleanupTask {

    private final PendingRegistrationRepository pendingRegistrationRepository;

    public PendingRegistrationCleanupTask(
            PendingRegistrationRepository pendingRegistrationRepository
    ) {
        this.pendingRegistrationRepository = pendingRegistrationRepository;
    }

    // Runs automatically at minute 0 of every hour
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void purgeExpiredPendingRegistrations() {
        pendingRegistrationRepository.deleteByExpiresAtBefore(OffsetDateTime.now());
    }
}