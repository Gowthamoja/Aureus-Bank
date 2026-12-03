package org.bank.bms.compliance.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "compliance_alerts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_compliance_alert_customer_tx_type",
                        columnNames = {
                                "customer_id",
                                "triggering_transaction_id",
                                "alert_type"
                        }
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
public class ComplianceAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id", nullable = false)
    private Customer customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "triggering_transaction_id", nullable = false)
    private Transaction triggeringTransaction;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "investigation_case_id")
    private AmlInvestigationCase investigationCase;

    @Enumerated(EnumType.STRING)
    @Column(name = "alert_type", nullable = false, length = 50)
    private AmlAlertType alertType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ComplianceAlertStatus status =
            ComplianceAlertStatus.OPEN;

    @Column(name = "investigation_notes", columnDefinition = "TEXT")
    private String investigationNotes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reviewed_by_user_id")
    private User reviewedBy;

    @Column(name = "reviewed_at")
    private OffsetDateTime reviewedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
