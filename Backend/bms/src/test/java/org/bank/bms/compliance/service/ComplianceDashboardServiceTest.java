package org.bank.bms.compliance.service;

import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ComplianceDashboardServiceTest {
    @Mock ComplianceAlertRepository repository;
    @InjectMocks ComplianceDashboardService service;

    @Test void getDashboardSummary_shouldAggregateAllAlertStatuses() {
        when(repository.count()).thenReturn(20L);
        when(repository.countByStatus(ComplianceAlertStatus.OPEN)).thenReturn(4L);
        when(repository.countByStatus(ComplianceAlertStatus.UNDER_INVESTIGATION)).thenReturn(3L);
        when(repository.countByStatus(ComplianceAlertStatus.ESCALATED)).thenReturn(2L);
        when(repository.countByStatus(ComplianceAlertStatus.REPORTING)).thenReturn(1L);
        when(repository.countByStatus(ComplianceAlertStatus.STR_SUBMITTED)).thenReturn(2L);
        when(repository.countByStatus(ComplianceAlertStatus.CLOSED)).thenReturn(5L);
        when(repository.countByStatus(ComplianceAlertStatus.DISMISSED)).thenReturn(3L);
        var result = service.getDashboardSummary();
        assertThat(result.totalAlerts()).isEqualTo(20);
        assertThat(result.openAlerts()).isEqualTo(4);
        assertThat(result.underInvestigationAlerts()).isEqualTo(3);
        assertThat(result.escalatedAlerts()).isEqualTo(2);
        assertThat(result.reportingAlerts()).isEqualTo(1);
        assertThat(result.strSubmittedAlerts()).isEqualTo(2);
        assertThat(result.closedAlerts()).isEqualTo(5);
        assertThat(result.dismissedAlerts()).isEqualTo(3);
        verify(repository, times(7)).countByStatus(any(ComplianceAlertStatus.class));
    }
}
