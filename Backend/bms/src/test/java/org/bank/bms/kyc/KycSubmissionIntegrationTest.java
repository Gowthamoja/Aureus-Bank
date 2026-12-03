package org.bank.bms.kyc;

import org.bank.bms.kyc.entity.KycSubmission;
import org.bank.bms.kyc.repository.KycSubmissionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class KycSubmissionIntegrationTest {

    private static final String BASE_URL = "/api/v1/kyc/submissions";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private KycSubmissionRepository kycSubmissionRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    // Email delivery is outside the scope of KYC integration tests.
    @MockitoBean
    private JavaMailSender javaMailSender;

    private String customerSubject;
    private Customer customer;

    @BeforeEach
    void setUp() {
        customerSubject = "kyc-customer-" + UUID.randomUUID();

        User user = new User(
                customerSubject,
                customerSubject + "@example.com"
        );
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        user = userRepository.save(user);

        customer = new Customer(
                user,
                "Integration",
                "Customer",
                null,
                "9876543210",
                "Test Street",
                "Hyderabad",
                "500001"
        );

        customer = customerRepository.save(customer);
    }

    private User createReviewer() {
        String subject = "kyc-reviewer-" + UUID.randomUUID();

        User reviewer = new User(
                subject,
                subject + "@example.com"
        );
        reviewer.setRole("KYC_REVIEWER");
        reviewer.setStatus("ACTIVE");
        reviewer = userRepository.save(reviewer);

        // EmployeeStatusFilter requires a real, active employee record
        // for every authenticated employee role, including KYC_REVIEWER.
        Employee employee = new Employee(
                reviewer,
                "KYC",
                "Reviewer",
                "KYC-" + UUID.randomUUID()
        );
        employee.setStatus("ACTIVE");
        employeeRepository.save(employee);

        return reviewer;
    }

    private Customer createAnotherCustomer() {
        String subject = "other-customer-" + UUID.randomUUID();

        User user = new User(
                subject,
                subject + "@example.com"
        );
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        user = userRepository.save(user);

        return customerRepository.save(
                new Customer(
                        user,
                        "Other",
                        "Customer",
                        null,
                        "9876543211",
                        "Other Street",
                        "Hyderabad",
                        "500002"
                )
        );
    }

    private KycSubmission createSubmission(
            Customer owner,
            String documentType,
            String documentNumber,
            String submissionStatus
    ) {
        KycSubmission submission = new KycSubmission();
        submission.setCustomer(owner);
        submission.setDocumentType(documentType);
        submission.setDocumentNumber(documentNumber);
        submission.setStatus(submissionStatus);

        return kycSubmissionRepository.saveAndFlush(submission);
    }

    private MockMultipartFile validPdf() {
        byte[] pdf = createPdfBytes();

        return new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                pdf
        );
    }

    private byte[] createPdfBytes() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();

        write(out, "%PDF-1.4\n");

        int object1 = out.size();
        write(out, "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n");

        int object2 = out.size();
        write(out, "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n");

        int object3 = out.size();
        write(out, "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 300 300] /Contents 4 0 R /Resources << >> >>\nendobj\n");

        int object4 = out.size();
        write(out, "4 0 obj\n<< /Length 0 >>\nstream\n\nendstream\nendobj\n");

        int xref = out.size();

        write(out, "xref\n0 5\n");
        write(out, "0000000000 65535 f \n");
        write(out, String.format("%010d 00000 n \n", object1));
        write(out, String.format("%010d 00000 n \n", object2));
        write(out, String.format("%010d 00000 n \n", object3));
        write(out, String.format("%010d 00000 n \n", object4));

        write(out, "trailer\n<< /Size 5 /Root 1 0 R >>\n");
        write(out, "startxref\n" + xref + "\n%%EOF\n");

        return out.toByteArray();
    }

    private void write(ByteArrayOutputStream out, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.US_ASCII);
        out.write(bytes, 0, bytes.length);
    }

    @Test
    void shouldReturnUnauthorized_whenRequestHasNoJwt() throws Exception {
        mockMvc.perform(get(BASE_URL))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldSubmitKyc_whenCustomerUploadsValidDocument() throws Exception {
        mockMvc.perform(multipart(BASE_URL)
                        .file(validPdf())
                        .param("customerId", customer.getId().toString())
                        .param("documentType", "PASSPORT")
                        .param("documentNumber", "PASS-" + UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentType").value("PASSPORT"))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldRejectKycSubmission_whenDocumentTypeIsInvalid() throws Exception {
        mockMvc.perform(multipart(BASE_URL)
                        .file(validPdf())
                        .param("customerId", customer.getId().toString())
                        .param("documentType", "PASSPORT_INVALID")
                        .param("documentNumber", "INVALID-123")
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectKycSubmission_whenRequiredFieldsAreMissing() throws Exception {
        mockMvc.perform(multipart(BASE_URL)
                        .file(validPdf())
                        .param("customerId", customer.getId().toString())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldIgnoreSuppliedCustomerId_andUseAuthenticatedCustomersProfile() throws Exception {
        Customer anotherCustomer = createAnotherCustomer();

        mockMvc.perform(multipart(BASE_URL)
                        .file(validPdf())
                        // This parameter is not part of the request DTO. The service
                        // must resolve the profile from the authenticated JWT instead.
                        .param("customerId", anotherCustomer.getId().toString())
                        .param("documentType", "PASSPORT")
                        .param("documentNumber", "PASS-" + UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(customer.getId().toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldDenySubmission_whenUserIsReviewer() throws Exception {
        User reviewer = createReviewer();

        mockMvc.perform(multipart(BASE_URL)
                        .file(validPdf())
                        .param("customerId", customer.getId().toString())
                        .param("documentType", "PASSPORT")
                        .param("documentNumber", "PASS-" + UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(reviewer.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_KYC_REVIEWER"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnOwnSubmissions_whenCustomerListsKyc() throws Exception {
        createSubmission(customer, "PASSPORT", "PASS-OWN-1", "PENDING");

        mockMvc.perform(get(BASE_URL)
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].documentType").value("PASSPORT"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void shouldFilterSubmissions_whenStatusIsProvided() throws Exception {
        createSubmission(customer, "PASSPORT", "PASS-PENDING", "PENDING");
        createSubmission(customer, "VOTER_ID", "VOTER-VERIFIED", "VERIFIED");

        mockMvc.perform(get(BASE_URL)
                        .param("status", "PENDING")
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void shouldReturnSubmission_whenCustomerRequestsOwnSubmission() throws Exception {
        KycSubmission submission = createSubmission(
                customer, "PASSPORT", "PASS-DETAILS", "PENDING"
        );

        mockMvc.perform(get(BASE_URL + "/{id}", submission.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(submission.getId().toString()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void shouldDenyAccess_whenCustomerRequestsAnotherCustomersSubmission() throws Exception {
        Customer anotherCustomer = createAnotherCustomer();
        KycSubmission submission = createSubmission(
                anotherCustomer, "PASSPORT", "PASS-OTHER", "PENDING"
        );

        mockMvc.perform(get(BASE_URL + "/{id}", submission.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnNotFound_whenSubmissionDoesNotExist() throws Exception {
        mockMvc.perform(get(BASE_URL + "/{id}", UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldVerifySubmission_whenReviewerApprovesKyc() throws Exception {
        User reviewer = createReviewer();
        KycSubmission submission = createSubmission(
                customer, "PASSPORT", "PASS-REVIEW", "PENDING"
        );

        mockMvc.perform(post(BASE_URL + "/{id}/review", submission.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(reviewer.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_KYC_REVIEWER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "decision": "VERIFIED",
                                  "comments": "Documents verified"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));
    }

    @Test
    void shouldDenyReview_whenCallerIsCustomer() throws Exception {
        KycSubmission submission = createSubmission(
                customer, "PASSPORT", "PASS-NO-REVIEW", "PENDING"
        );

        mockMvc.perform(post(BASE_URL + "/{id}/review", submission.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(customerSubject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "decision": "VERIFIED",
                                  "comments": "Not authorized"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectReview_whenDecisionIsInvalid() throws Exception {
        User reviewer = createReviewer();
        KycSubmission submission = createSubmission(
                customer, "PASSPORT", "PASS-INVALID-DECISION", "PENDING"
        );

        mockMvc.perform(post(BASE_URL + "/{id}/review", submission.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(reviewer.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_KYC_REVIEWER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "decision": "APPROVED",
                                  "comments": "Invalid decision"
                                }
                                """))
                .andExpect(status().isBadRequest());
    }
}