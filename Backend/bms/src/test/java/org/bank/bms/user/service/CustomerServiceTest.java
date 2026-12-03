package org.bank.bms.user.service;

import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.CustomerProfileRequestDto;
import org.bank.bms.user.dto.CustomerProfileResponseDto;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void updateMyProfile_shouldUpdateAndReturnProfile_whenUserAndCustomerExist() {
        String subject = "keycloak-subject-123";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);
        customer.setFirstName("John");
        customer.setLastName("Doe");

        CustomerProfileRequestDto request = new CustomerProfileRequestDto(
                "9876543210",
                LocalDate.of(1995, 5, 15),
                "123 Main St",
                "Hyderabad",
                "500001"
        );

        when(userRepository.findByKeycloakSubject(subject)).thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId)).thenReturn(Optional.of(customer));
        when(customerRepository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));

        CustomerProfileResponseDto response = customerService.updateMyProfile(subject, request);

        assertNotNull(response);
        assertEquals(customerId, response.customerId());
        assertEquals("John", response.firstName());
        assertEquals("Doe", response.lastName());
        assertEquals("9876543210", response.phone());
        assertEquals(LocalDate.of(1995, 5, 15), response.dateOfBirth());
        assertEquals("123 Main St", response.addressLine());
        assertEquals("Hyderabad", response.city());
        assertEquals("500001", response.postalCode());

        verify(customerRepository).save(customer);
    }

    @Test
    void updateMyProfile_shouldThrowResourceNotFound_whenUserNotFound() {
        String subject = "unknown-subject";
        CustomerProfileRequestDto request = new CustomerProfileRequestDto(
                "9876543210",
                LocalDate.of(1995, 5, 15),
                "123 Main St",
                "Hyderabad",
                "500001"
        );

        when(userRepository.findByKeycloakSubject(subject)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> customerService.updateMyProfile(subject, request));
        verifyNoInteractions(customerRepository);
    }

    @Test
    void updateMyProfile_shouldThrowResourceNotFound_whenCustomerNotFound() {
        String subject = "keycloak-subject-123";
        UUID userId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        CustomerProfileRequestDto request = new CustomerProfileRequestDto(
                "9876543210",
                LocalDate.of(1995, 5, 15),
                "123 Main St",
                "Hyderabad",
                "500001"
        );

        when(userRepository.findByKeycloakSubject(subject)).thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> customerService.updateMyProfile(subject, request));
    }
}