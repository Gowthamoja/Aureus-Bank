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
        name = "principal_officer_reviews",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_principal_review_alert",
                        columnNames = "compliance_alert_id"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class PrincipalOfficerReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "compliance_alert_id",
            nullable = false
    )
    private ComplianceAlert complianceAlert;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "principal_officer_user_id",
            nullable = false
    )
    private User principalOfficer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private PrincipalOfficerDecision decision;

    @Column(name = "decision_notes", nullable = false, length = 2000)
    private String decisionNotes;

    @Column(name = "reviewed_at", nullable = false)
    private OffsetDateTime reviewedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = OffsetDateTime.now();

        if (reviewedAt == null) {
            reviewedAt = OffsetDateTime.now();
        }
    }
}
