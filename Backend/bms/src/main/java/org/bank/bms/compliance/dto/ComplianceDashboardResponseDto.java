
package org.bank.bms.compliance.dto;

public record ComplianceDashboardResponseDto(

        long totalAlerts,

        long openAlerts,

        long underInvestigationAlerts,

        long escalatedAlerts,

        long reportingAlerts,

        long strSubmittedAlerts,

        long closedAlerts,

        long dismissedAlerts

) {}
