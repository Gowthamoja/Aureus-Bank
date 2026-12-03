package org.bank.bms.user.service;

import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.UserMeResponseDto;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private CustomerRepository customerRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void getMyProfile_shouldReturnIncompleteProfile_whenCustomerDetailsAreMissing() {

        String subject = "customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User user = new User(subject, "customer@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);
        customer.setFirstName("John");
        customer.setLastName("Doe");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        UserMeResponseDto response = userService.getMyProfile(subject);

        assertNotNull(response);
        assertEquals(userId, response.userId());
        assertEquals(customerId, response.customerId());
        assertEquals("customer@example.com", response.email());
        assertEquals("John", response.firstName());
        assertEquals("Doe", response.lastName());
        assertEquals("CUSTOMER", response.role());
        assertEquals("ACTIVE", response.status());
        assertEquals(false, response.profileCompleted());
    }

    @Test
    void getMyProfile_shouldReturnCompletedProfile_whenAllCustomerDetailsExist() {

        String subject = "customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User user = new User(subject, "customer@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);
        customer.setFirstName("John");
        customer.setLastName("Doe");
        customer.setPhone("9876543210");
        customer.setDateOfBirth(LocalDate.of(1995, 5, 15));
        customer.setAddressLine("123 Main Street");
        customer.setCity("Hyderabad");
        customer.setPostalCode("500001");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        UserMeResponseDto response = userService.getMyProfile(subject);

        assertNotNull(response);
        assertEquals(customerId, response.customerId());
        assertEquals(true, response.profileCompleted());
    }

    @Test
    void getMyProfile_shouldReturnIncompleteProfile_whenCustomerRecordDoesNotExist() {

        String subject = "customer-subject";
        UUID userId = UUID.randomUUID();

        User user = new User(subject, "customer@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.empty());

        UserMeResponseDto response = userService.getMyProfile(subject);

        assertNotNull(response);
        assertNull(response.customerId());
        assertEquals(false, response.profileCompleted());
    }

    @Test
    void getMyProfile_shouldReturnStaffProfileWithoutCustomerDetails_whenUserIsStaff() {

        String subject = "staff-subject";
        UUID userId = UUID.randomUUID();

        User user = new User(subject, "staff@example.com");
        user.setId(userId);
        user.setRole("BANK_STAFF");
        user.setStatus("ACTIVE");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        UserMeResponseDto response = userService.getMyProfile(subject);

        assertNotNull(response);
        assertEquals(userId, response.userId());
        assertNull(response.customerId());
        assertEquals("staff@example.com", response.email());
        assertNull(response.firstName());
        assertNull(response.lastName());
        assertEquals("BANK_STAFF", response.role());
        assertEquals(true, response.profileCompleted());
    }

    @Test
    void getMyProfile_shouldThrowNotFound_whenUserDoesNotExist() {

        String subject = "unknown-subject";

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> userService.getMyProfile(subject)
        );

        verify(userRepository).findByKeycloakSubject(subject);
    }
}