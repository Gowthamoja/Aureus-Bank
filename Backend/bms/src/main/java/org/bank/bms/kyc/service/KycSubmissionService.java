//https://www.deepthought.education/
package org.bank.bms.kyc.service;

import jakarta.persistence.EntityManager;
import org.bank.bms.kyc.dto.KycReviewRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionResponseDto;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.kyc.entity.KycReview;
import org.bank.bms.kyc.entity.KycSubmission;
import org.bank.bms.user.entity.User;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.kyc.repository.KycReviewRepository;
import org.bank.bms.kyc.repository.KycSubmissionRepository;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.kyc.storage.KycDocumentStorageService;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class KycSubmissionService {

    private final CustomerRepository customerRepository;
    private final KycSubmissionRepository kycSubmissionRepository;
    private final EntityManager entityManager;
    private final KycReviewRepository kycReviewRepository;
    private final UserRepository userRepository;
    private final KycDocumentStorageService kycDocumentStorageService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    public KycSubmissionService(
            CustomerRepository customerRepository,
            KycSubmissionRepository kycSubmissionRepository,
            EntityManager entityManager,
            KycReviewRepository kycReviewRepository,
            UserRepository userRepository,
            KycDocumentStorageService kycDocumentStorageService,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher
            ) {

        this.customerRepository = customerRepository;
        this.kycSubmissionRepository = kycSubmissionRepository;
        this.entityManager = entityManager;
        this.kycReviewRepository = kycReviewRepository;
        this.userRepository = userRepository;
        this.kycDocumentStorageService = kycDocumentStorageService;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
    }


    // Submit KYC for the authenticated customer's own profile
    @Transactional
    public KycSubmissionResponseDto submitKyc(
            KycSubmissionRequestDto request,
            MultipartFile documentFile,
            String userSubject,
            String ipAddress
    ) {

        User authenticatedUser = userRepository
                .findByKeycloakSubject(userSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No database user is linked to the authenticated Keycloak account"));

        if (!"ACTIVE".equals(authenticatedUser.getStatus())) {
            throw new AccessDeniedException("User account is not active");
        }

        if (!"CUSTOMER".equals(authenticatedUser.getRole())) {
            throw new AccessDeniedException("Only customers can submit KYC");
        }

        // Automatically resolve the Customer profile attached to the logged-in User
        Customer customer = customerRepository
                .findByUser_Id(authenticatedUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found for authenticated user"));

        // Store the uploaded document after authorization checks
        String storedFilename = kycDocumentStorageService.storeFile(documentFile);

        KycSubmission submission = new KycSubmission();
        submission.setCustomer(customer);
        submission.setDocumentType(request.documentType());
        submission.setDocumentNumber(request.documentNumber());
        submission.setDocumentFilePath(storedFilename);
        submission.setStatus("PENDING");

        KycSubmission savedSubmission =
                kycSubmissionRepository.saveAndFlush(submission);

        entityManager.refresh(savedSubmission);

        auditLogService.logAction(
                userSubject,
                "KYC_SUBMITTED",
                "KYC_SUBMISSION",
                savedSubmission.getId(),
                "Customer submitted KYC documents of type "
                        + savedSubmission.getDocumentType(),
                ipAddress
        );

        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        authenticatedUser.getId(),
                        "KYC Submitted Successfully",
                        "Your KYC documents have been submitted successfully "
                                + "and are awaiting verification.",
                        NotificationType.KYC
                )
        );

        return toResponseDto(savedSubmission);
    }


    // Retrieve submissions according to the authenticated user's role
    @Transactional(readOnly = true)
    public List<KycSubmissionResponseDto> getSubmissionsForUser(
            String userSubject, String status) {

        User user = userRepository.findByKeycloakSubject(userSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No database user is linked to the authenticated Keycloak account"));

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new AccessDeniedException("User account is not active");
        }

        List<KycSubmission> submissions;

        if ("KYC_REVIEWER".equals(user.getRole())) {
            if (status == null || status.isBlank()) {
                submissions = kycSubmissionRepository.findAll();
            } else {
                submissions = kycSubmissionRepository.findByStatus(
                        status.trim().toUpperCase(Locale.ROOT));
            }
        } else if ("CUSTOMER".equals(user.getRole())) {
            Customer customer = customerRepository.findByUser_Id(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Customer profile not found for authenticated user"));

            if (status == null || status.isBlank()) {
                submissions = kycSubmissionRepository.findByCustomerId(
                        customer.getId());
            } else {
                submissions = kycSubmissionRepository.findByCustomerIdAndStatus(
                        customer.getId(),
                        status.trim().toUpperCase(Locale.ROOT));
            }
        } else {
            throw new AccessDeniedException(
                    "User is not authorized to view KYC submissions");
        }

        return submissions.stream()
                .map(this::toResponseDto)
                .toList();
    }

    // Retrieve one submission by ID
    @Transactional(readOnly = true)
    public KycSubmissionResponseDto getSubmissionById(
            UUID id, String userSubject) {

        User user = userRepository.findByKeycloakSubject(userSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No database user is linked to the authenticated Keycloak account"));

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new AccessDeniedException("User account is not active");
        }

        KycSubmission submission = kycSubmissionRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KYC submission not found with ID: " + id));

        if ("KYC_REVIEWER".equals(user.getRole())) {
            return toResponseDto(submission);
        }

        if ("CUSTOMER".equals(user.getRole())) {
            Customer customer = customerRepository.findByUser_Id(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Customer profile not found for authenticated user"));

            if (!submission.getCustomer().getId().equals(customer.getId())) {
                throw new AccessDeniedException(
                        "You are not authorized to view this KYC submission");
            }

            return toResponseDto(submission);
        }

        throw new AccessDeniedException(
                "User is not authorized to view KYC submissions");
    }

    // Review a KYC submission using the authenticated Keycloak identity
    @Transactional
    public KycSubmissionResponseDto reviewSubmission(
            UUID submissionId,
            KycReviewRequestDto request,
            String reviewerSubject,
            String ipAddress
    ) {

        KycSubmission submission = kycSubmissionRepository.findById(submissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "KYC submission not found with ID: " + submissionId));

        if (!"PENDING".equals(submission.getStatus())
                && !"UNDER_REVIEW".equals(submission.getStatus())) {
            throw new IllegalStateException(
                    "Only PENDING or UNDER_REVIEW submissions can be reviewed");
        }

        User reviewer = userRepository.findByKeycloakSubject(reviewerSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "No database user is linked to the authenticated Keycloak account"));

        if (!"ACTIVE".equals(reviewer.getStatus())) {
            throw new AccessDeniedException("Reviewer account is not active");
        }

        if (!"KYC_REVIEWER".equals(reviewer.getRole())) {
            throw new AccessDeniedException(
                    "User is not authorized to review KYC submissions");
        }

        KycReview review = new KycReview();
        review.setSubmission(submission);
        review.setReviewer(reviewer);
        review.setDecision(request.decision());
        review.setComments(request.comments());

        submission.setStatus(request.decision());

        kycReviewRepository.save(review);

        KycSubmission savedSubmission =
                kycSubmissionRepository.saveAndFlush(submission);

        entityManager.refresh(savedSubmission);

        String auditAction;

        if ("VERIFIED".equals(request.decision())) {
            auditAction = "KYC_APPROVED";
        } else if ("REJECTED".equals(request.decision())) {
            auditAction = "KYC_REJECTED";
        } else if ("REQUIRES_CORRECTION".equals(request.decision())) {
            auditAction = "KYC_CORRECTION_REQUESTED";
        } else {
            auditAction = "KYC_REVIEW_COMPLETED";
        }

        auditLogService.logAction(
                reviewerSubject,
                auditAction,
                "KYC_SUBMISSION",
                savedSubmission.getId(),
                "KYC submission reviewed with decision: "
                        + request.decision()
                        + (request.comments() != null
                        && !request.comments().isBlank()
                        ? ". Comments: " + request.comments()
                        : ""),
                ipAddress
        );

        UUID customerUserId = savedSubmission
                .getCustomer()
                .getUser()
                .getId();

        switch (savedSubmission.getStatus()) {

            case "VERIFIED" -> eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            customerUserId,
                            "KYC Verified",
                            "Your KYC documents have been successfully verified.",
                            NotificationType.KYC
                    )
            );

            case "REJECTED" -> eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            customerUserId,
                            "KYC Rejected",
                            "Your KYC verification was rejected. Please review the feedback and submit again.",
                            NotificationType.KYC
                    )
            );

            case "REQUIRES_CORRECTION" -> eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            customerUserId,
                            "KYC Correction Required",
                            "Your KYC submission requires corrections. Please review the reviewer comments.",
                            NotificationType.KYC
                    )
            );
        }

        return toResponseDto(savedSubmission);
    }

    // Convert an entity into a response DTO
    private KycSubmissionResponseDto toResponseDto(
            KycSubmission submission) {

        return new KycSubmissionResponseDto(
                submission.getId(),
                submission.getCustomer().getId(),
                submission.getDocumentType(),
                submission.getDocumentNumber(),
                submission.getStatus(),
                submission.getSubmittedAt(),
                submission.getUpdatedAt()
        );
    }

    public Resource getKycDocument(UUID submissionId, String userSubject) {

        // Check that the requester is allowed to view this submission
        getSubmissionById(submissionId, userSubject);

        // Retrieve the submission record
        KycSubmission submission = kycSubmissionRepository
                .findById(submissionId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "KYC submission not found: " + submissionId
                        )
                );

        String filename = submission.getDocumentFilePath();

        if (filename == null || filename.isBlank()) {
            throw new ResourceNotFoundException(
                    "No document found for this KYC submission"
            );
        }

        return kycDocumentStorageService.loadFile(filename);
    }

}
