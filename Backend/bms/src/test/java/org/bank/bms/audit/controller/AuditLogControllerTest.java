package org.bank.bms.audit.controller;

import org.bank.bms.audit.dto.AuditLogResponseDto;
import org.bank.bms.audit.service.AuditLogService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AuditLogControllerTest {

    @Test
    void getAuditLogs_shouldDelegateAllFiltersAndPaginationToService() {
        AuditLogService service = mock(AuditLogService.class);
        AuditLogController controller = new AuditLogController(service);
        UUID actorId = UUID.randomUUID();
        UUID entityId = UUID.randomUUID();
        OffsetDateTime start = OffsetDateTime.parse("2026-11-01T00:00:00+05:30");
        OffsetDateTime end = OffsetDateTime.parse("2026-11-17T23:59:59+05:30");
        Page<AuditLogResponseDto> expected = new PageImpl<>(List.of());
        when(service.getAuditLogs("LOGIN", actorId, "USER", entityId,
                start, end, 1, 15)).thenReturn(expected);

        Page<AuditLogResponseDto> actual = controller.getAuditLogs(
                "LOGIN", actorId, "USER", entityId, start, end, 1, 15);

        assertThat(actual).isSameAs(expected);
        verify(service).getAuditLogs("LOGIN", actorId, "USER", entityId,
                start, end, 1, 15);
        verifyNoMoreInteractions(service);
    }

    @Test
    void getAuditLogs_shouldForwardNullOptionalFilters() {
        AuditLogService service = mock(AuditLogService.class);
        AuditLogController controller = new AuditLogController(service);
        Page<AuditLogResponseDto> expected = Page.empty();
        when(service.getAuditLogs(null, null, null, null, null, null, 0, 20))
                .thenReturn(expected);

        Page<AuditLogResponseDto> actual = controller.getAuditLogs(
                null, null, null, null, null, null, 0, 20);

        assertThat(actual).isSameAs(expected);
        verify(service).getAuditLogs(null, null, null, null, null, null, 0, 20);
    }

    @Test
    void getAuditLogs_shouldForwardBoundaryPaginationValues() {
        AuditLogService service = mock(AuditLogService.class);
        AuditLogController controller = new AuditLogController(service);
        when(service.getAuditLogs(null, null, null, null, null, null, 0, 100))
                .thenReturn(Page.empty());

        controller.getAuditLogs(null, null, null, null, null, null, 0, 100);

        verify(service).getAuditLogs(null, null, null, null, null, null, 0, 100);
    }
}
