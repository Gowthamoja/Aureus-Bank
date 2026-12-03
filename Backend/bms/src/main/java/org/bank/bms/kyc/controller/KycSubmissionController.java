
package org.bank.bms.kyc.controller;

import jakarta.validation.Valid;
import org.bank.bms.kyc.dto.KycReviewRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionRequestDto;
import org.bank.bms.kyc.dto.KycSubmissionResponseDto;
import org.bank.bms.kyc.service.KycSubmissionService;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.bank.bms.audit.util.AuditUtils;
import jakarta.servlet.http.HttpServletRequest;


import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/kyc/submissions")
public class KycSubmissionController {

    private final KycSubmissionService kycSubmissionService;

    public KycSubmissionController(
            KycSubmissionService kycSubmissionService) {
        this.kycSubmissionService = kycSubmissionService;
    }

    // Submit a new KYC request


    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<KycSubmissionResponseDto> submitKyc(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @ModelAttribute KycSubmissionRequestDto request,
            @RequestParam("file") MultipartFile file,
            HttpServletRequest httpRequest
    ) {

        String userSubject = jwt.getSubject();
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        KycSubmissionResponseDto response =
                kycSubmissionService.submitKyc(
                        request,
                        file,
                        userSubject,
                        ipAddress
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }



    // Get all submissions or filter by status

    @GetMapping
    public ResponseEntity<List<KycSubmissionResponseDto>> getSubmissions(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String status) {

        String userSubject = jwt.getSubject();

        List<KycSubmissionResponseDto> submissions =
                kycSubmissionService.getSubmissionsForUser(userSubject, status);

        return ResponseEntity.ok(submissions);
    }


    // Get one submission by ID

    @GetMapping("/{id}")
    public ResponseEntity<KycSubmissionResponseDto> getSubmissionById(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        String userSubject = jwt.getSubject();

        KycSubmissionResponseDto submission =
                kycSubmissionService.getSubmissionById(id, userSubject);

        return ResponseEntity.ok(submission);
    }


    // Review a KYC submission
    @PostMapping("/{id}/review")
    public ResponseEntity<KycSubmissionResponseDto> reviewSubmission(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody KycReviewRequestDto request,
            HttpServletRequest httpRequest
    ) {

        String reviewerSubject = jwt.getSubject();
        String ipAddress = AuditUtils.getClientIpAddress(httpRequest);

        KycSubmissionResponseDto response =
                kycSubmissionService.reviewSubmission(
                        id,
                        request,
                        reviewerSubject,
                        ipAddress
                );

        return ResponseEntity.ok(response);
    }

    // View an uploaded KYC document
    @GetMapping("/{id}/document")
    public ResponseEntity<Resource> getKycDocument(
            @PathVariable UUID id,
            @AuthenticationPrincipal Jwt jwt) {

        String userSubject = jwt.getSubject();

        Resource document = kycSubmissionService
                .getKycDocument(id, userSubject);

        String contentType = MediaTypeFactory
                .getMediaType(document)
                .orElse(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM)
                .toString();

        return ResponseEntity.ok()
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + document.getFilename() + "\""
                )
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .contentType(
                        org.springframework.http.MediaType.parseMediaType(contentType)
                )
                .body(document);
    }

}
