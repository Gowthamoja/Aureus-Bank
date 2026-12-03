package org.bank.bms.user.service;

import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.UserMeResponseDto;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;

    public UserService(
            UserRepository userRepository,
            CustomerRepository customerRepository
    ) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public UserMeResponseDto getMyProfile(String keycloakSubject) {

        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found for Keycloak identity"
                ));

        UUID customerId = null;
        String firstName = null;
        String lastName = null;

        // Profile completion is applicable only to customers.
        boolean profileCompleted = true;

        if ("CUSTOMER".equals(user.getRole())) {

            Customer customer = customerRepository.findByUser_Id(user.getId())
                    .orElse(null);

            if (customer != null) {
                customerId = customer.getId();
                firstName = customer.getFirstName();
                lastName = customer.getLastName();

                profileCompleted = isCustomerProfileComplete(customer);
            } else {
                profileCompleted = false;
            }
        }

        return new UserMeResponseDto(
                user.getId(),
                customerId,
                user.getEmail(),
                firstName,
                lastName,
                user.getRole(),
                user.getStatus(),
                profileCompleted
        );
    }

    private boolean isCustomerProfileComplete(Customer customer) {

        return hasText(customer.getFirstName())
                && hasText(customer.getLastName())
                && hasText(customer.getPhone())
                && customer.getDateOfBirth() != null
                && hasText(customer.getAddressLine())
                && hasText(customer.getCity())
                && hasText(customer.getPostalCode());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}