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
        name = "aml_case_principal_reviews",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_aml_case_principal_review_case",
                        columnNames = "investigation_case_id"
                )
        },
        indexes = {
                @Index(
                        name = "idx_aml_case_principal_review_officer",
                        columnList = "principal_officer_user_id, reviewed_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class AmlCasePrincipalReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "investigation_case_id",
            nullable = false,
            updatable = false
    )
    private AmlInvestigationCase investigationCase;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "principal_officer_user_id",
            nullable = false,
            updatable = false
    )
    private User principalOfficer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30, updatable = false)
    private PrincipalOfficerDecision decision;

    @Column(
            name = "decision_notes",
            nullable = false,
            length = 2000,
            updatable = false
    )
    private String decisionNotes;

    @Column(name = "reviewed_at", nullable = false, updatable = false)
    private OffsetDateTime reviewedAt;

    @PrePersist
    protected void onCreate() {
        if (reviewedAt == null) {
            reviewedAt = OffsetDateTime.now();
        }
    }
}
