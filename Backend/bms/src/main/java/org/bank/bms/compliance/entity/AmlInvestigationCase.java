package org.bank.bms.compliance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "aml_investigation_cases",
        indexes = {
                @Index(
                        name = "idx_aml_cases_status_updated",
                        columnList = "status, updated_at"
                ),
                @Index(
                        name = "idx_aml_cases_customer_created",
                        columnList = "customer_id, created_at"
                ),
                @Index(
                        name = "idx_aml_cases_assignee_status",
                        columnList = "assigned_to_user_id, status"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class AmlInvestigationCase {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(
            name = "case_reference",
            nullable = false,
            unique = true,
            length = 40
    )
    private String caseReference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 35)
    private AmlCaseStatus status = AmlCaseStatus.OPEN;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AmlCasePriority priority = AmlCasePriority.MEDIUM;

    @OneToMany(
            mappedBy = "investigationCase",
            fetch = FetchType.LAZY
    )
    private List<ComplianceAlert> alerts = new ArrayList<>();

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_to_user_id")
    private User assignedTo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opened_by_user_id")
    private User openedBy;

    @OneToOne(
            mappedBy = "investigationCase",
            fetch = FetchType.LAZY
    )
    private AmlCasePrincipalReview principalOfficerReview;

    @Version
    @Column(nullable = false)
    private Long version;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;
}
