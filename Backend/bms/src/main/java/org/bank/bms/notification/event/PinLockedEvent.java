package org.bank.bms.notification.event;

import java.time.OffsetDateTime;

public record PinLockedEvent(
        String userEmail,
        String customerName,
        OffsetDateTime lockedUntil
) {}