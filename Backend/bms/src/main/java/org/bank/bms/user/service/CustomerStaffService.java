package org.bank.bms.user.service;

import org.bank.bms.account.dto.AccountStaffSummaryDto;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.CustomerStaffDetailsDto;
import org.bank.bms.user.dto.CustomerStaffSummaryDto;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
public class CustomerStaffService {

    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    public CustomerStaffService(
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            UserRepository userRepository,
            AuditLogService auditLogService
    ) {
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public Page<CustomerStaffSummaryDto> searchCustomers(
            String staffSubject,
            String query,
            Pageable pageable,
            String ipAddress
    ) {
        requireActiveBankStaff(staffSubject);
        if (query == null || query.trim().length() < 2) {
            throw new IllegalArgumentException("Enter at least 2 characters to search customers");
        }
        String term = query.trim();
        auditLogService.logAction(staffSubject, "CUSTOMER_SUPPORT_DIRECTORY_SEARCHED", "CUSTOMER", null,
                "Bank staff searched the customer support directory", ipAddress);
        return customerRepository.searchForStaff(term, pageable)
                .map(customer -> new CustomerStaffSummaryDto(
                        customer.getId(), customer.getFirstName(), customer.getLastName(),
                        customer.getUser().getEmail(), customer.getPhone(), customer.getUser().getStatus(),
                        accountRepository.countByCustomerId(customer.getId())
                ));
    }

    @Transactional
    public CustomerStaffDetailsDto getCustomerDetails(
            UUID customerId,
            String staffSubject,
            String ipAddress
    ) {
        requireActiveBankStaff(staffSubject);
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

        auditLogService.logAction(
                staffSubject,
                "CUSTOMER_SUPPORT_PROFILE_VIEWED",
                "CUSTOMER",
                customerId,
                "Bank staff accessed customer support details",
                ipAddress
        );

        OffsetDateTime lockedUntil = customer.getPinLockedUntil();
        boolean locked = lockedUntil != null && lockedUntil.isAfter(OffsetDateTime.now());
        boolean configured = customer.getTransactionPinHash() != null && !customer.isPinResetRequired();

        return new CustomerStaffDetailsDto(
                customer.getId(), customer.getFirstName(), customer.getLastName(),
                customer.getUser().getEmail(), customer.getPhone(), customer.getUser().getStatus(),
                configured, locked, locked ? lockedUntil : null, customer.isPinResetRequired(),
                accountRepository.findByCustomerId(customerId).stream()
                        .map(this::toAccountSummary).toList()
        );
    }

    private CustomerStaffDetailsDto.AccountSummary toAccountSummary(Account account) {
        return new CustomerStaffDetailsDto.AccountSummary(
                account.getId(), account.getAccountNumber(), account.getAccountType(),
                account.getBalance(), account.getStatus(), account.getCurrency(), account.getCreatedAt()
        );
    }

    private void requireActiveBankStaff(String subject) {
        User user = userRepository.findByKeycloakSubject(subject)
                .orElseThrow(() -> new ResourceNotFoundException("Staff user profile not found"));
        if (!"ACTIVE".equals(user.getStatus()) || !"BANK_STAFF".equals(user.getRole())) {
            throw new AccessDeniedException("Only active bank staff can access customer support records");
        }
    }
}
