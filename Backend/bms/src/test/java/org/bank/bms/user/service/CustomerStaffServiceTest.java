package org.bank.bms.user.service;

import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerStaffServiceTest {

    @Mock private CustomerRepository customerRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private UserRepository userRepository;
    @Mock private AuditLogService auditLogService;
    @InjectMocks private CustomerStaffService service;

    @Test
    void searchCustomersRequiresActiveBankStaffAndAuditsDirectorySearch() {
        User staff = new User("staff-subject", "staff@aureus.test");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setFirstName("Asha");
        customer.setLastName("Rao");
        customer.setPhone("9999999999");
        User customerUser = new User("customer-subject", "asha@example.test");
        customer.setUser(customerUser);

        when(userRepository.findByKeycloakSubject("staff-subject")).thenReturn(Optional.of(staff));
        when(customerRepository.searchForStaff(eq("Asha"), any()))
                .thenReturn(new PageImpl<>(List.of(customer), PageRequest.of(0, 10), 1));
        when(accountRepository.countByCustomerId(customer.getId())).thenReturn(1L);

        var result = service.searchCustomers("staff-subject", "Asha", PageRequest.of(0, 10), "127.0.0.1");

        assertEquals(1, result.getTotalElements());
        assertEquals("Asha", result.getContent().getFirst().firstName());
        assertEquals("asha@example.test", result.getContent().getFirst().email());
        verify(auditLogService).logAction("staff-subject", "CUSTOMER_SUPPORT_DIRECTORY_SEARCHED",
                "CUSTOMER", null, "Bank staff searched the customer support directory", "127.0.0.1");
    }

    @Test
    void getCustomerDetailsReturnsPinStateAndAuditsProfileAccess() {
        UUID customerId = UUID.randomUUID();
        User staff = new User("staff-subject", "staff@aureus.test");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");
        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setFirstName("Asha");
        customer.setLastName("Rao");
        customer.setPhone("9999999999");
        customer.setUser(new User("customer-subject", "asha@example.test"));
        customer.setPinResetRequired(true);

        when(userRepository.findByKeycloakSubject("staff-subject")).thenReturn(Optional.of(staff));
        when(customerRepository.findById(customerId)).thenReturn(Optional.of(customer));
        when(accountRepository.findByCustomerId(customerId)).thenReturn(List.of());

        var result = service.getCustomerDetails(customerId, "staff-subject", "127.0.0.1");

        assertEquals(customerId, result.customerId());
        assertTrue(result.transactionPinResetRequired());
        assertFalse(result.transactionPinConfigured());
        assertTrue(result.accounts().isEmpty());
        verify(auditLogService).logAction("staff-subject", "CUSTOMER_SUPPORT_PROFILE_VIEWED",
                "CUSTOMER", customerId, "Bank staff accessed customer support details", "127.0.0.1");
    }
}
