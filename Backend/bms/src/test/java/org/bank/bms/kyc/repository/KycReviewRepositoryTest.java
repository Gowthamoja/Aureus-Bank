
package org.bank.bms.kyc.repository;

import org.bank.bms.kyc.entity.KycReview;
import org.bank.bms.kyc.entity.KycSubmission;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
class KycReviewRepositoryTest {

    @Autowired
    private KycReviewRepository kycReviewRepository;

    @Autowired
    private KycSubmissionRepository kycSubmissionRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void shouldFindReviewsBySubmissionId() {
        Customer customer = createCustomer();
        User reviewer = createUser("reviewer");

        KycSubmission submission = createSubmission(
                customer, "PENDING", "PASSPORT-101"
        );

        KycReview review = createReview(
                submission, reviewer, "VERIFIED", "Documents verified"
        );

        List<KycReview> results =
                kycReviewRepository.findBySubmissionId(submission.getId());

        assertThat(results)
                .extracting(KycReview::getId)
                .contains(review.getId());
    }

    @Test
    void shouldFindReviewsByReviewerId() {
        Customer customer = createCustomer();

        User reviewer = createUser("reviewer");
        User anotherReviewer = createUser("another-reviewer");

        KycSubmission firstSubmission = createSubmission(
                customer, "PENDING", "PASSPORT-102"
        );

        KycSubmission secondSubmission = createSubmission(
                customer, "PENDING", "PASSPORT-103"
        );

        KycReview expectedReview = createReview(
                firstSubmission, reviewer, "VERIFIED", "Verified"
        );

        createReview(
                secondSubmission, anotherReviewer, "REJECTED", "Invalid document"
        );

        List<KycReview> results =
                kycReviewRepository.findByReviewerId(reviewer.getId());

        assertThat(results)
                .extracting(KycReview::getId)
                .containsExactly(expectedReview.getId());

        assertThat(results)
                .allMatch(review ->
                        review.getReviewer().getId().equals(reviewer.getId()));
    }

    private User createUser(String prefix) {
        String uniqueId = UUID.randomUUID().toString();

        User user = new User(
                prefix + "-" + uniqueId,
                prefix + "-" + uniqueId + "@example.com"
        );

        return userRepository.saveAndFlush(user);
    }

    private Customer createCustomer() {
        User customerUser = createUser("customer");

        Customer customer = new Customer(
                customerUser,
                "Test",
                "Customer",
                LocalDate.of(2000, 1, 1),
                "9876543210",
                "Test Address",
                "Hyderabad",
                "500001"
        );

        return customerRepository.saveAndFlush(customer);
    }

    private KycSubmission createSubmission(
            Customer customer,
            String status,
            String documentNumber) {

        KycSubmission submission = new KycSubmission();

        submission.setCustomer(customer);
        submission.setDocumentType("PASSPORT");
        submission.setDocumentNumber(documentNumber);
        submission.setDocumentFilePath("test/" + documentNumber + ".pdf");
        submission.setStatus(status);

        return kycSubmissionRepository.saveAndFlush(submission);
    }

    private KycReview createReview(
            KycSubmission submission,
            User reviewer,
            String decision,
            String comments) {

        KycReview review = new KycReview();

        review.setSubmission(submission);
        review.setReviewer(reviewer);
        review.setDecision(decision);
        review.setComments(comments);

        return kycReviewRepository.saveAndFlush(review);
    }
}
