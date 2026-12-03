package org.bank.bms.transaction.repository;

import org.bank.bms.transaction.entity.StaffWithdrawalVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StaffWithdrawalVerificationRepository
        extends JpaRepository<StaffWithdrawalVerification, UUID> {
}
