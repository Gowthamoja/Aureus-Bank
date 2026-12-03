package org.bank.bms.account;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.auth.service.KeycloakUserService;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private KeycloakUserService keycloakUserService;

    @MockitoBean
    private JavaMailSender javaMailSender;

    private String subject;
    private Customer customer;

    @BeforeEach
    void setUp() {
        subject = "integration-" + UUID.randomUUID();

        User user = new User(
                subject,
                subject + "@example.com"
        );

        user = userRepository.save(user);

        customer = new Customer(
                user,
                "Integration",
                "Test",
                null,
                "9876543210",
                "Test Street",
                "Hyderabad",
                "500001"
        );

        customer = customerRepository.save(customer);
    }

    private Account createAccount(
            Customer accountOwner,
            String accountNumber,
            AccountStatus accountStatus
    ) {
        Account account = new Account();
        account.setCustomer(accountOwner);
        account.setAccountNumber(accountNumber);
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(accountStatus);
        account.setCurrency("INR");

        return accountRepository.save(account);
    }

    private User createBankStaff() {
        String staffSubject = "staff-" + UUID.randomUUID();

        User staff = new User(
                staffSubject,
                staffSubject + "@example.com"
        );

        staff.setRole("BANK_STAFF");
        staff.setStatus("ACTIVE");
        staff = userRepository.save(staff);

        Employee employee = new Employee(
                staff,
                "Integration",
                "Staff",
                "EMP-" + UUID.randomUUID()
        );
        employee.setStatus("ACTIVE");
        employeeRepository.save(employee);

        return staff;
    }

    @Test
    void shouldReturnUnauthorized_whenRequestHasNoJwt() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnEmptyList_whenCustomerHasNoAccounts() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/me")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void shouldReturnNotFound_whenUserProfileDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/me")
                        .with(jwt().jwt(jwt -> jwt.subject("missing-" + UUID.randomUUID()))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnNotFound_whenCustomerProfileDoesNotExist() throws Exception {
        String orphanSubject = "orphan-" + UUID.randomUUID();

        userRepository.save(new User(
                orphanSubject,
                orphanSubject + "@example.com"
        ));

        mockMvc.perform(get("/api/v1/accounts/me")
                        .with(jwt().jwt(jwt -> jwt.subject(orphanSubject))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnAccounts_whenCustomerHasAccounts() throws Exception {
        createAccount(
                customer,
                "10" + UUID.randomUUID().toString().replace("-", "").substring(0, 10),
                AccountStatus.PENDING
        );

        mockMvc.perform(get("/api/v1/accounts/me")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].accountType").value("SAVINGS"))
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void shouldReturnAccount_whenCustomerOwnsAccount() throws Exception {
        Account account = createAccount(
                customer, "100000000101", AccountStatus.PENDING
        );

        mockMvc.perform(get("/api/v1/accounts/{accountId}", account.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(account.getId().toString()))
                .andExpect(jsonPath("$.accountNumber").value("100000000101"));
    }

    @Test
    void shouldReturnNotFound_whenAccountIdDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/{accountId}", UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldDenyAccess_whenAccountBelongsToAnotherCustomer() throws Exception {
        String otherSubject = "other-" + UUID.randomUUID();

        User otherUser = userRepository.save(new User(
                otherSubject,
                otherSubject + "@example.com"
        ));

        Customer otherCustomer = customerRepository.save(
                new Customer(
                        otherUser,
                        "Other",
                        "Customer",
                        null,
                        "9876543211",
                        "Other Street",
                        "Hyderabad",
                        "500002"
                )
        );

        Account otherAccount = createAccount(
                otherCustomer, "100000000102", AccountStatus.PENDING
        );

        mockMvc.perform(get("/api/v1/accounts/{accountId}", otherAccount.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnAccount_whenAccountNumberExists() throws Exception {
        createAccount(
                customer, "100000000103", AccountStatus.PENDING
        );

        mockMvc.perform(get("/api/v1/accounts/number/{accountNumber}", "100000000103")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value("100000000103"));
    }

    @Test
    void shouldReturnNotFound_whenAccountNumberDoesNotExist() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/number/{accountNumber}", "199999999999")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldDenyAccess_whenAccountNumberBelongsToAnotherCustomer() throws Exception {
        String otherSubject = "other-" + UUID.randomUUID();

        User otherUser = userRepository.save(new User(
                otherSubject,
                otherSubject + "@example.com"
        ));

        Customer otherCustomer = customerRepository.save(
                new Customer(
                        otherUser,
                        "Other",
                        "Customer",
                        null,
                        "9876543212",
                        "Other Street",
                        "Hyderabad",
                        "500003"
                )
        );

        createAccount(
                otherCustomer, "100000000104", AccountStatus.PENDING
        );

        mockMvc.perform(get("/api/v1/accounts/number/{accountNumber}", "100000000104")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnBadRequest_whenAccountTypeIsMissing() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldRejectAccountCreation_whenKycIsNotVerified() throws Exception {
        mockMvc.perform(post("/api/v1/accounts")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"accountType":"SAVINGS"}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void shouldDenyReview_whenCallerIsNotBankStaff() throws Exception {
        Account account = createAccount(
                customer, "100000000105", AccountStatus.PENDING
        );

        mockMvc.perform(post("/api/v1/accounts/{accountId}/review", account.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"APPROVE"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldApproveAccount_whenActiveBankStaffReviewsIt() throws Exception {
        User staff = createBankStaff();

        Account account = createAccount(
                customer, "100000000106", AccountStatus.PENDING
        );

        mockMvc.perform(post("/api/v1/accounts/{accountId}/review", account.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(staff.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"APPROVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void shouldReturnNotFound_whenStaffReviewsMissingAccount() throws Exception {
        User staff = createBankStaff();

        mockMvc.perform(post("/api/v1/accounts/{accountId}/review", UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(staff.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"decision":"APPROVE"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldFreezeAccount_whenActiveBankStaffRequestsFreeze() throws Exception {
        User staff = createBankStaff();

        Account account = createAccount(
                customer, "100000000107", AccountStatus.ACTIVE
        );

        mockMvc.perform(post("/api/v1/accounts/{accountId}/status", account.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(staff.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action":"FREEZE","reason":"Customer requested a temporary account freeze"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"));
    }

    @Test
    void shouldDenyStatusUpdate_whenCallerIsNotBankStaff() throws Exception {
        Account account = createAccount(
                customer, "100000000108", AccountStatus.ACTIVE
        );

        mockMvc.perform(post("/api/v1/accounts/{accountId}/status", account.getId())
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action":"FREEZE","reason":"Customer requested a temporary account freeze"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldReturnNotFound_whenStaffUpdatesMissingAccount() throws Exception {
        User staff = createBankStaff();

        mockMvc.perform(post("/api/v1/accounts/{accountId}/status", UUID.randomUUID())
                        .with(jwt().jwt(jwt -> jwt.subject(staff.getKeycloakSubject()))
                                .authorities(new SimpleGrantedAuthority("ROLE_BANK_STAFF")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"action":"FREEZE","reason":"Customer requested a temporary account freeze"}
                                """))
                .andExpect(status().isNotFound());
    }
}