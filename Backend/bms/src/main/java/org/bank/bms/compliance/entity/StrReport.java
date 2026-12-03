package org.bank.bms.compliance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bank.bms.user.entity.User;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "str_reports",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_str_report_review",
                        columnNames = "principal_officer_review_id"
                ),
                @UniqueConstraint(
                        name = "uk_str_report_case",
                        columnNames = "investigation_case_id"
                ),
                @UniqueConstraint(
                        name = "uk_str_report_reference",
                        columnNames = "report_reference"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class StrReport {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /*
     * Legacy alert-level report association.
     * Retained for existing records and legacy workflows.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "principal_officer_review_id")
    private PrincipalOfficerReview principalOfficerReview;

    /*
     * New case-level report association.
     * New case-management reports use this relationship.
     */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "investigation_case_id")
    private AmlInvestigationCase investigationCase;

    @Column(
            name = "report_reference",
            nullable = false,
            length = 50
    )
    private String reportReference;

    @Column(
            name = "report_details",
            nullable = false,
            columnDefinition = "TEXT"
    )
    private String reportDetails;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StrReportStatus status = StrReportStatus.DRAFT;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prepared_by_user_id", nullable = false)
    private User preparedBy;

    @Column(name = "prepared_at")
    private OffsetDateTime preparedAt;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        OffsetDateTime now = OffsetDateTime.now();

        if (createdAt == null) {
            createdAt = now;
        }

        if (updatedAt == null) {
            updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = OffsetDateTime.now();
    }
}
