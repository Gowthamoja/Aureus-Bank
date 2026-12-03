
package org.bank.bms.user.service;

import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.user.dto.CustomerProfileRequestDto;
import org.bank.bms.user.dto.CustomerProfileResponseDto;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;

    public CustomerService(
            UserRepository userRepository,
            CustomerRepository customerRepository
    ) {
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(readOnly = true)
    public CustomerProfileResponseDto getMyProfile(String keycloakSubject) {

        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found for Keycloak identity"
                ));

        Customer customer = customerRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        return toResponse(customer);
    }

    @Transactional
    public CustomerProfileResponseDto updateMyProfile(
            String keycloakSubject,
            CustomerProfileRequestDto request
    ) {
        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found for Keycloak identity"
                ));

        Customer customer = customerRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        customer.setPhone(request.phone());
        customer.setDateOfBirth(request.dateOfBirth());
        customer.setAddressLine(request.addressLine());
        customer.setCity(request.city());
        customer.setPostalCode(request.postalCode());

        Customer updatedCustomer = customerRepository.save(customer);

        return toResponse(updatedCustomer);
    }

    private CustomerProfileResponseDto toResponse(Customer customer) {
        return new CustomerProfileResponseDto(
                customer.getId(),
                customer.getFirstName(),
                customer.getLastName(),
                customer.getPhone(),
                customer.getDateOfBirth(),
                customer.getAddressLine(),
                customer.getCity(),
                customer.getPostalCode()
        );
    }
}
