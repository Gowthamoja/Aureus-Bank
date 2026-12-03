package org.bank.bms.user.dto;

import java.time.OffsetDateTime;

public record PinStatusResponseDto(
        boolean configured,
        boolean locked,
        OffsetDateTime lockedUntil,
        boolean resetRequired
) {
}
