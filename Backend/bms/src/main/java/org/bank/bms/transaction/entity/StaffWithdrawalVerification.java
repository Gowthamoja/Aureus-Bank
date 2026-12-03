package org.bank.bms.transaction.entity;

import org.bank.bms.employee.entity.Employee;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "staff_withdrawal_verifications",
        indexes = {
                @Index(name = "idx_staff_withdrawal_verifications_employee", columnList = "employee_id"),
                @Index(name = "idx_staff_withdrawal_verifications_verified_at", columnList = "verified_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class StaffWithdrawalVerification {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false, unique = true)
    private Transaction transaction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_method", nullable = false, length = 40)
    private StaffVerificationMethod verificationMethod;

    @Column(name = "identity_verified", nullable = false)
    private boolean identityVerified;

    @Column(name = "verification_reference", length = 100)
    private String verificationReference;

    @Column(name = "verification_notes", nullable = false, length = 500)
    private String verificationNotes;

    @Column(name = "verified_at", nullable = false, updatable = false)
    private OffsetDateTime verifiedAt;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @PrePersist
    protected void onCreate() {
        if (verifiedAt == null) {
            verifiedAt = OffsetDateTime.now();
        }
    }
}
