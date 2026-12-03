package org.bank.bms.compliance.controller;

import org.bank.bms.compliance.dto.ComplianceDashboardResponseDto;
import org.bank.bms.compliance.service.ComplianceDashboardService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ComplianceDashboardControllerTest {
    @Mock ComplianceDashboardService service;
    @InjectMocks ComplianceDashboardController controller;

    @Test void getDashboardSummary_shouldReturnServiceSummary() {
        var expected = new ComplianceDashboardResponseDto(10, 2, 1, 2, 1, 1, 2, 1);
        when(service.getDashboardSummary()).thenReturn(expected);
        assertThat(controller.getDashboardSummary()).isEqualTo(expected);
    }
}
