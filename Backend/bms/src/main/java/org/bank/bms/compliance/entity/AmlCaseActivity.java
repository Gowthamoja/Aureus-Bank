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
        name = "aml_case_activities",
        indexes = {
                @Index(
                        name = "idx_aml_case_activities_case_created",
                        columnList = "case_id, created_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class AmlCaseActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "case_id",
            nullable = false,
            updatable = false
    )
    private AmlInvestigationCase investigationCase;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "activity_type",
            nullable = false,
            length = 40,
            updatable = false
    )
    private AmlCaseActivityType activityType;

    @Column(
            nullable = false,
            columnDefinition = "TEXT",
            updatable = false
    )
    private String message;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id", updatable = false)
    private User actor;

    @Column(name = "related_alert_id", updatable = false)
    private UUID relatedAlertId;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = OffsetDateTime.now();
        }
    }
}
