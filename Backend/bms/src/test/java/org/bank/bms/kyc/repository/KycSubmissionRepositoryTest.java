
package org.bank.bms.kyc.repository;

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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = Replace.NONE)
class KycSubmissionRepositoryTest {

    @Autowired
    private KycSubmissionRepository kycSubmissionRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void shouldFindSubmissionsByCustomerId() {
        Customer customer = createCustomer();

        KycSubmission submission = createSubmission(
                customer, "PENDING", "PASSPORT-001"
        );

        List<KycSubmission> results =
                kycSubmissionRepository.findByCustomerId(customer.getId());

        assertThat(results)
                .extracting(KycSubmission::getId)
                .contains(submission.getId());
    }

    @Test
    void shouldFindSubmissionsByStatus() {
        Customer customer = createCustomer();

        KycSubmission pending = createSubmission(
                customer, "PENDING", "PASSPORT-002"
        );

        createSubmission(customer, "VERIFIED", "PASSPORT-003");

        List<KycSubmission> results =
                kycSubmissionRepository.findByStatus("PENDING");

        assertThat(results)
                .extracting(KycSubmission::getId)
                .contains(pending.getId());

        assertThat(results)
                .allMatch(submission ->
                        "PENDING".equals(submission.getStatus()));
    }

    @Test
    void shouldFindSubmissionsByCustomerIdAndStatus() {
        Customer customer = createCustomer();

        KycSubmission pending = createSubmission(
                customer, "PENDING", "PASSPORT-004"
        );

        createSubmission(customer, "VERIFIED", "PASSPORT-005");

        List<KycSubmission> results =
                kycSubmissionRepository.findByCustomerIdAndStatus(
                        customer.getId(), "PENDING"
                );

        assertThat(results)
                .extracting(KycSubmission::getId)
                .containsExactly(pending.getId());
    }

    @Test
    void shouldFindLatestSubmissionForCustomer() throws InterruptedException {
        Customer customer = createCustomer();

        createSubmission(customer, "PENDING", "PASSPORT-006");

        // Ensure the second submission has a later creation timestamp.
        Thread.sleep(20);

        KycSubmission newer = createSubmission(
                customer, "VERIFIED", "PASSPORT-007"
        );

        Optional<KycSubmission> latest =
                kycSubmissionRepository
                        .findTopByCustomerIdOrderBySubmittedAtDesc(
                                customer.getId()
                        );

        assertThat(latest).isPresent();
        assertThat(latest.get().getId()).isEqualTo(newer.getId());
        assertThat(latest.get().getStatus()).isEqualTo("VERIFIED");
    }

    private Customer createCustomer() {
        String uniqueId = UUID.randomUUID().toString();

        User user = new User(
                "kyc-test-" + uniqueId,
                "kyc-test-" + uniqueId + "@example.com"
        );

        user = userRepository.saveAndFlush(user);

        Customer customer = new Customer(
                user,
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
}
