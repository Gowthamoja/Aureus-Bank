package org.bank.bms.kyc.repository;

import org.bank.bms.kyc.entity.KycSubmission;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import java.util.UUID;

public interface KycSubmissionRepository
        extends JpaRepository<KycSubmission, UUID> {

    List<KycSubmission> findByCustomerId(UUID customerId);

    List<KycSubmission> findByStatus(String status);

    List<KycSubmission> findByCustomerIdAndStatus(
            UUID customerId, String status);

    Optional<KycSubmission> findTopByCustomerIdOrderBySubmittedAtDesc(
            UUID customerId
    );

    long countByStatus(String status);

}