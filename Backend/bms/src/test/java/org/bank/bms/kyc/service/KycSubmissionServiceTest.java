package org.bank.bms.kyc.service;

import jakarta.persistence.EntityManager;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.kyc.dto.KycReviewRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionResponseDto;
import org.bank.bms.kyc.entity.KycReview;
import org.bank.bms.kyc.entity.KycSubmission;
import org.bank.bms.kyc.repository.KycReviewRepository;
import org.bank.bms.kyc.repository.KycSubmissionRepository;
import org.bank.bms.kyc.storage.KycDocumentStorageService;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KycSubmissionServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private KycSubmissionRepository kycSubmissionRepository;

    @Mock
    private EntityManager entityManager;

    @Mock
    private KycReviewRepository kycReviewRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private KycDocumentStorageService kycDocumentStorageService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private KycSubmissionService kycSubmissionService;

    @Test
    void submitKyc_shouldThrowException_whenUserIsNotLinked() {
        String subject = "test-keycloak-subject";

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> kycSubmissionService.submitKyc(null, null, subject, "127.0.0.1")
        );

        verify(userRepository).findByKeycloakSubject(subject);

        verifyNoInteractions(
                customerRepository,
                kycSubmissionRepository,
                kycDocumentStorageService
        );
    }

    @Test
    void submitKyc_shouldThrowException_whenUserIsInactive() {
        String subject = "inactive-user-subject";

        User user = new User(subject, "inactive@example.com");
        user.setStatus("INACTIVE");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        assertThrows(
                AccessDeniedException.class,
                () -> kycSubmissionService.submitKyc(null, null, subject, "127.0.0.1")
        );

        verifyNoInteractions(
                customerRepository,
                kycSubmissionRepository,
                kycDocumentStorageService
        );
    }

    @Test
    void submitKyc_shouldCreateSubmission_whenCustomerIsActiveAndOwnsProfile() {
        String subject = "active-user-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID submissionId = UUID.randomUUID();

        User user = new User(subject, "active@example.com");
        user.setId(userId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                "TEST-PASSPORT-123"
        );

        MultipartFile document = new MockMultipartFile(
                "file",
                "passport.pdf",
                "application/pdf",
                "%PDF-1.4 test document".getBytes()
        );

        String storedFilename = UUID.randomUUID() + ".pdf";
        OffsetDateTime now = OffsetDateTime.now();

        KycSubmission saved = new KycSubmission();
        saved.setId(submissionId);
        saved.setCustomer(customer);
        saved.setDocumentType("PASSPORT");
        saved.setDocumentNumber("TEST-PASSPORT-123");
        saved.setDocumentFilePath(storedFilename);
        saved.setStatus("PENDING");
        saved.setSubmittedAt(now);
        saved.setUpdatedAt(now);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));
        when(kycDocumentStorageService.storeFile(document))
                .thenReturn(storedFilename);
        when(kycSubmissionRepository.saveAndFlush(any(KycSubmission.class)))
                .thenReturn(saved);

        KycSubmissionResponseDto response =
                kycSubmissionService.submitKyc(request, document, subject, "127.0.0.1");

        assertNotNull(response);
        assertEquals(submissionId, response.id());
        assertEquals(customerId, response.customerId());
        assertEquals("PASSPORT", response.documentType());
        assertEquals("TEST-PASSPORT-123", response.documentNumber());
        assertEquals("PENDING", response.status());
        assertEquals(now, response.submittedAt());
        assertEquals(now, response.updatedAt());

        verify(kycDocumentStorageService).storeFile(document);
        verify(kycSubmissionRepository).saveAndFlush(
                argThat(submission ->
                        storedFilename.equals(submission.getDocumentFilePath())
                )
        );
        verify(entityManager).refresh(saved);
    }

    @Test
    void submitKyc_shouldThrowException_whenUserIsNotACustomer() {
        String subject = "reviewer-subject";

        User user = new User(subject, "reviewer@example.com");
        user.setId(UUID.randomUUID());
        user.setStatus("ACTIVE");
        user.setRole("KYC_REVIEWER");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        assertThrows(
                AccessDeniedException.class,
                () -> kycSubmissionService.submitKyc(null, null, subject, "127.0.0.1")
        );

        verifyNoInteractions(
                customerRepository,
                kycSubmissionRepository,
                kycReviewRepository,
                entityManager,
                kycDocumentStorageService
        );
    }

    @Test
    void submitKyc_shouldThrowException_whenCustomerProfileDoesNotExist() {
        String subject = "active-user-subject";
        UUID userId = UUID.randomUUID();

        User user = new User(subject, "active@example.com");
        user.setId(userId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        KycSubmissionRequestDto request = new KycSubmissionRequestDto(
                "PASSPORT",
                "TEST-PASSPORT-789"
        );

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> kycSubmissionService.submitKyc(request, null, subject, "127.0.0.1")
        );

        verifyNoInteractions(
                kycSubmissionRepository,
                kycReviewRepository,
                entityManager,
                kycDocumentStorageService
        );
    }

    @Test
    void reviewSubmission_shouldApproveKyc_whenReviewerIsActiveAndAuthorized() {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String reviewerSubject = "reviewer-subject";

        User customerUser = new User("cust-sub", "cust@example.com");
        customerUser.setId(UUID.randomUUID());

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(customerUser);

        KycSubmission submission = new KycSubmission();
        submission.setId(submissionId);
        submission.setCustomer(customer);
        submission.setDocumentType("PASSPORT");
        submission.setDocumentNumber("TEST-PASSPORT-123");
        submission.setStatus("PENDING");

        User reviewer = new User(reviewerSubject, "reviewer@example.com");
        reviewer.setId(UUID.randomUUID());
        reviewer.setStatus("ACTIVE");
        reviewer.setRole("KYC_REVIEWER");

        KycReviewRequestDto request = new KycReviewRequestDto(
                "VERIFIED",
                "Documents verified successfully"
        );

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.of(submission));
        when(userRepository.findByKeycloakSubject(reviewerSubject))
                .thenReturn(Optional.of(reviewer));
        when(kycSubmissionRepository.saveAndFlush(submission))
                .thenReturn(submission);

        KycSubmissionResponseDto response =
                kycSubmissionService.reviewSubmission(
                        submissionId, request, reviewerSubject, "127.0.0.1"
                );

        assertNotNull(response);
        assertEquals(submissionId, response.id());
        assertEquals("VERIFIED", response.status());

        verify(kycReviewRepository).save(argThat(review ->
                "VERIFIED".equals(review.getDecision())
                        && "Documents verified successfully"
                        .equals(review.getComments())
                        && review.getSubmission() == submission
                        && review.getReviewer() == reviewer
        ));

        verify(kycSubmissionRepository).saveAndFlush(submission);
        verify(entityManager).refresh(submission);
    }

    @Test
    void reviewSubmission_shouldThrowException_whenUserIsNotReviewer() {
        UUID submissionId = UUID.randomUUID();

        KycSubmission submission = new KycSubmission();
        submission.setId(submissionId);
        submission.setStatus("PENDING");

        User customer = new User(
                "customer-subject",
                "customer@example.com"
        );
        customer.setStatus("ACTIVE");
        customer.setRole("CUSTOMER");

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.of(submission));
        when(userRepository.findByKeycloakSubject("customer-subject"))
                .thenReturn(Optional.of(customer));

        KycReviewRequestDto request =
                new KycReviewRequestDto("VERIFIED", "Documents verified");

        assertThrows(
                AccessDeniedException.class,
                () -> kycSubmissionService.reviewSubmission(
                        submissionId, request, "customer-subject", "127.0.0.1"
                )
        );

        verify(kycReviewRepository, never()).save(any(KycReview.class));
        verify(kycSubmissionRepository, never())
                .saveAndFlush(any(KycSubmission.class));
    }

    @Test
    void reviewSubmission_shouldThrowException_whenReviewerIsInactive() {
        UUID submissionId = UUID.randomUUID();

        KycSubmission submission = new KycSubmission();
        submission.setId(submissionId);
        submission.setStatus("PENDING");

        User reviewer = new User(
                "reviewer-subject",
                "reviewer@example.com"
        );
        reviewer.setStatus("INACTIVE");
        reviewer.setRole("KYC_REVIEWER");

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.of(submission));
        when(userRepository.findByKeycloakSubject("reviewer-subject"))
                .thenReturn(Optional.of(reviewer));

        KycReviewRequestDto request =
                new KycReviewRequestDto("VERIFIED", "Documents verified");

        assertThrows(
                AccessDeniedException.class,
                () -> kycSubmissionService.reviewSubmission(
                        submissionId, request, "reviewer-subject", "127.0.0.1"
                )
        );

        verify(kycReviewRepository, never()).save(any(KycReview.class));
        verify(kycSubmissionRepository, never())
                .saveAndFlush(any(KycSubmission.class));
    }

    @Test
    void reviewSubmission_shouldThrowException_whenSubmissionIsAlreadyFinalized() {
        UUID submissionId = UUID.randomUUID();

        KycSubmission submission = new KycSubmission();
        submission.setId(submissionId);
        submission.setStatus("VERIFIED");

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.of(submission));

        KycReviewRequestDto request =
                new KycReviewRequestDto("REJECTED", "Documents rejected");

        assertThrows(
                IllegalStateException.class,
                () -> kycSubmissionService.reviewSubmission(
                        submissionId, request, "reviewer-subject", "127.0.0.1"
                )
        );

        verify(userRepository, never())
                .findByKeycloakSubject(anyString());
        verify(kycReviewRepository, never()).save(any(KycReview.class));
        verify(kycSubmissionRepository, never())
                .saveAndFlush(any(KycSubmission.class));
    }

    @Test
    void reviewSubmission_shouldRejectKyc_whenReviewerRejectsSubmission() {
        UUID submissionId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User customerUser = new User(
                "customer-subject",
                "customer@example.com"
        );
        customerUser.setId(UUID.randomUUID());

        Customer customer = new Customer(
                customerUser,
                "Test",
                "Customer",
                LocalDate.of(2000, 1, 1),
                "9876543210",
                "Test Street",
                "Hyderabad",
                "500001"
        );
        customer.setId(customerId);

        KycSubmission submission = new KycSubmission();
        submission.setId(submissionId);
        submission.setCustomer(customer);
        submission.setStatus("PENDING");

        User reviewer = new User(
                "reviewer-subject",
                "reviewer@example.com"
        );
        reviewer.setStatus("ACTIVE");
        reviewer.setRole("KYC_REVIEWER");

        KycReviewRequestDto request = new KycReviewRequestDto(
                "REJECTED",
                "The submitted document could not be verified"
        );

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.of(submission));
        when(userRepository.findByKeycloakSubject("reviewer-subject"))
                .thenReturn(Optional.of(reviewer));
        when(kycSubmissionRepository.saveAndFlush(submission))
                .thenReturn(submission);

        KycSubmissionResponseDto response =
                kycSubmissionService.reviewSubmission(
                        submissionId, request, "reviewer-subject", "127.0.0.1"
                );

        assertEquals("REJECTED", response.status());

        verify(kycReviewRepository).save(argThat(review ->
                "REJECTED".equals(review.getDecision())
                        && "The submitted document could not be verified"
                        .equals(review.getComments())
                        && review.getSubmission() == submission
                        && review.getReviewer() == reviewer
        ));

        verify(kycSubmissionRepository).saveAndFlush(submission);
        verify(entityManager).refresh(submission);
    }

    @Test
    void reviewSubmission_shouldThrowException_whenSubmissionDoesNotExist() {
        UUID submissionId = UUID.randomUUID();

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.empty());

        KycReviewRequestDto request =
                new KycReviewRequestDto("VERIFIED", "Documents verified");

        assertThrows(
                ResourceNotFoundException.class,
                () -> kycSubmissionService.reviewSubmission(
                        submissionId, request, "reviewer-subject", "127.0.0.1"
                )
        );

        verify(userRepository, never())
                .findByKeycloakSubject(anyString());
        verify(kycReviewRepository, never()).save(any(KycReview.class));
        verify(kycSubmissionRepository, never())
                .saveAndFlush(any(KycSubmission.class));
    }

    @Test
    void reviewSubmission_shouldThrowException_whenReviewerIsNotFound() {
        UUID submissionId = UUID.randomUUID();

        KycSubmission submission = new KycSubmission();
        submission.setId(submissionId);
        submission.setStatus("PENDING");

        when(kycSubmissionRepository.findById(submissionId))
                .thenReturn(Optional.of(submission));
        when(userRepository.findByKeycloakSubject("missing-reviewer"))
                .thenReturn(Optional.empty());

        KycReviewRequestDto request =
                new KycReviewRequestDto("VERIFIED", "Documents verified");

        assertThrows(
                ResourceNotFoundException.class,
                () -> kycSubmissionService.reviewSubmission(
                        submissionId, request, "missing-reviewer", "127.0.0.1"
                )
        );

        verify(kycReviewRepository, never()).save(any(KycReview.class));
        verify(kycSubmissionRepository, never())
                .saveAndFlush(any(KycSubmission.class));
    }
}