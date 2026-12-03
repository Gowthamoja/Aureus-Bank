
package org.bank.bms.compliance.service;

import org.bank.bms.compliance.dto.ComplianceDashboardResponseDto;
import org.bank.bms.compliance.entity.ComplianceAlertStatus;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ComplianceDashboardService {

    private final ComplianceAlertRepository complianceAlertRepository;

    public ComplianceDashboardService(
            ComplianceAlertRepository complianceAlertRepository
    ) {
        this.complianceAlertRepository = complianceAlertRepository;
    }

    public ComplianceDashboardResponseDto getDashboardSummary() {

        long totalAlerts = complianceAlertRepository.count();

        long openAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.OPEN
        );

        long underInvestigationAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.UNDER_INVESTIGATION
        );

        long escalatedAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.ESCALATED
        );

        long reportingAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.REPORTING
        );

        long strSubmittedAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.STR_SUBMITTED
        );

        long closedAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.CLOSED
        );

        long dismissedAlerts = complianceAlertRepository.countByStatus(
                ComplianceAlertStatus.DISMISSED
        );

        return new ComplianceDashboardResponseDto(
                totalAlerts,
                openAlerts,
                underInvestigationAlerts,
                escalatedAlerts,
                reportingAlerts,
                strSubmittedAlerts,
                closedAlerts,
                dismissedAlerts
        );
    }
}
