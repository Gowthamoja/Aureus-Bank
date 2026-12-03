package org.bank.bms.loan.entity;

import org.bank.bms.transaction.entity.Transaction;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "loan_late_payment_charges",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_late_charge_schedule",
                columnNames = "repayment_schedule_id"
        )
)
@Getter
@Setter
@NoArgsConstructor
public class LoanLatePaymentCharge {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loan_id", nullable = false)
    private Loan loan;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "repayment_schedule_id", nullable = false, unique = true)
    private LoanRepaymentSchedule repaymentSchedule;

    @Column(name = "charge_percentage", nullable = false, precision = 5, scale = 2)
    private BigDecimal chargePercentage;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LatePaymentChargeStatus status = LatePaymentChargeStatus.OUTSTANDING;

    @Column(name = "assessed_at", nullable = false, updatable = false)
    private OffsetDateTime assessedAt;

    @Column(name = "paid_at")
    private OffsetDateTime paidAt;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "transaction_id", unique = true)
    private Transaction transaction;

    @PrePersist
    protected void onCreate() {
        if (assessedAt == null) {
            assessedAt = OffsetDateTime.now();
        }
    }
}
