package org.bank.bms.kyc.repository;

import org.bank.bms.kyc.entity.KycReview;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface KycReviewRepository
        extends JpaRepository<KycReview, UUID> {

    List<KycReview> findBySubmissionId(UUID submissionId);

    List<KycReview> findByReviewerId(UUID reviewerId);

}
