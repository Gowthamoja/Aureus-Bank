package org.bank.bms.compliance.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.dto.StrReportRequestDto;
import org.bank.bms.compliance.entity.*;
import org.bank.bms.compliance.repository.*;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StrReportServiceTest {

    @Mock StrReportRepository reportRepository;
    @Mock PrincipalOfficerReviewRepository reviewRepository;
    @Mock AmlCasePrincipalReviewRepository caseReviewRepository;
    @Mock AmlInvestigationCaseRepository caseRepository;
    @Mock ComplianceAlertRepository alertRepository;
    @Mock AmlCaseActivityRepository activityRepository;
    @Mock AuditLogService auditLogService;

    private StrReportService service;
    private User officer;
    private UUID caseId;
    private UUID reportId;

    @BeforeEach
    void setUp() {
        service = new StrReportService(
                reportRepository,
                reviewRepository,
                caseReviewRepository,
                caseRepository,
                alertRepository,
                activityRepository,
                auditLogService
        );

        officer = new User("principal", "principal@example.com");
        officer.setId(UUID.randomUUID());
        officer.setStatus("ACTIVE");
        officer.setRole("PRINCIPAL_OFFICER");

        caseId = UUID.randomUUID();
        reportId = UUID.randomUUID();
    }

    @Test
    void createLegacyDraft_shouldKeepLegacyReviewAssociation() {
        UUID alertId = UUID.randomUUID();
        ComplianceAlert alert = new ComplianceAlert();
        alert.setId(alertId);
        alert.setStatus(ComplianceAlertStatus.REPORTING);

        PrincipalOfficerReview review = new PrincipalOfficerReview();
        review.setId(UUID.randomUUID());
        review.setComplianceAlert(alert);
        review.setPrincipalOfficer(officer);
        review.setDecision(PrincipalOfficerDecision.STR_REQUIRED);

        when(reviewRepository.findByComplianceAlert_IdForUpdate(alertId))
                .thenReturn(Optional.of(review));
        when(reportRepository.existsByPrincipalOfficerReview_Id(review.getId()))
                .thenReturn(false);
        when(reportRepository.save(any(StrReport.class))).thenAnswer(invocation -> {
            StrReport report = invocation.getArgument(0);
            report.setId(reportId);
            return report;
        });

        StrReport result = service.createDraft(
                alertId,
                new StrReportRequestDto("  Investigation findings  "),
                officer,
                "127.0.0.1"
        );

        assertThat(result.getPrincipalOfficerReview()).isSameAs(review);
        assertThat(result.getInvestigationCase()).isNull();
        assertThat(result.getReportDetails()).isEqualTo("Investigation findings");
        verify(auditLogService).logAction(
                eq("principal"),
                eq("STR_REPORT_DRAFT_CREATED"),
                eq("STR_REPORT"),
                eq(reportId),
                anyString(),
                eq("127.0.0.1")
        );
    }

    @Test
    void createCaseDraft_shouldCreateCaseOwnedReportAndActivity() {
        AmlInvestigationCase investigationCase = new AmlInvestigationCase();
        investigationCase.setId(caseId);
        investigationCase.setStatus(AmlCaseStatus.REPORTING);

        AmlCasePrincipalReview review = new AmlCasePrincipalReview();
        review.setId(UUID.randomUUID());
        review.setInvestigationCase(investigationCase);
        review.setPrincipalOfficer(officer);
        review.setDecision(PrincipalOfficerDecision.STR_REQUIRED);

        when(caseRepository.findByIdForUpdate(caseId))
                .thenReturn(Optional.of(investigationCase));
        when(caseReviewRepository.findByInvestigationCase_Id(caseId))
                .thenReturn(Optional.of(review));
        when(reportRepository.existsByInvestigationCase_Id(caseId))
                .thenReturn(false);
        when(reportRepository.save(any(StrReport.class))).thenAnswer(invocation -> {
            StrReport report = invocation.getArgument(0);
            report.setId(reportId);
            return report;
        });

        StrReport result = service.createCaseDraft(
                caseId,
                new StrReportRequestDto("Case-level investigation findings"),
                officer,
                "127.0.0.1"
        );

        assertThat(result.getInvestigationCase()).isSameAs(investigationCase);
        assertThat(result.getPrincipalOfficerReview()).isNull();
        assertThat(result.getStatus()).isEqualTo(StrReportStatus.DRAFT);
        verify(activityRepository).save(any(AmlCaseActivity.class));
        verify(auditLogService).logAction(
                eq("principal"),
                eq("AML_CASE_STR_DRAFT_CREATED"),
                eq("STR_REPORT"),
                eq(reportId),
                anyString(),
                eq("127.0.0.1")
        );
    }

    @Test
    void prepareCaseReport_shouldUseCaseReviewOwnershipAndUpdateStatus() {
        AmlInvestigationCase investigationCase = new AmlInvestigationCase();
        investigationCase.setId(caseId);
        investigationCase.setStatus(AmlCaseStatus.REPORTING);

        AmlCasePrincipalReview review = new AmlCasePrincipalReview();
        review.setInvestigationCase(investigationCase);
        review.setPrincipalOfficer(officer);
        investigationCase.setPrincipalOfficerReview(review);

        StrReport report = new StrReport();
        report.setId(reportId);
        report.setInvestigationCase(investigationCase);
        report.setPreparedBy(officer);
        report.setStatus(StrReportStatus.DRAFT);
        report.setReportReference("STR-TEST");

        when(reportRepository.findByIdForUpdate(reportId))
                .thenReturn(Optional.of(report));
        when(reportRepository.save(report)).thenReturn(report);

        StrReport result = service.prepareReport(reportId, officer, "127.0.0.1");

        assertThat(result.getStatus()).isEqualTo(StrReportStatus.PREPARED);
        assertThat(result.getPreparedAt()).isNotNull();
        verify(activityRepository).save(any(AmlCaseActivity.class));
    }
}
