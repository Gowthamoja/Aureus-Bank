package org.bank.bms.user.repository;

import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class CustomerRepositoryTest {

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void userLookupMethods_returnCustomerWithItsUserRelationship() {
        String uniqueSuffix = UUID.randomUUID().toString();
        User user = userRepository.saveAndFlush(
                new User("customer-repository-" + uniqueSuffix,
                        "customer-" + uniqueSuffix + "@example.com")
        );
        Customer customer = customerRepository.saveAndFlush(
                new Customer(
                        user,
                        "Test",
                        "Customer",
                        LocalDate.of(1990, 1, 1),
                        null,
                        null,
                        null,
                        null
                )
        );

        assertThat(customerRepository.findByUser_Id(user.getId()))
                .contains(customer);
        assertThat(customerRepository.findByUserId(user.getId()))
                .contains(customer);
        assertThat(customerRepository.findByUser_Id(user.getId()).orElseThrow()
                .getUser().getId()).isEqualTo(user.getId());
    }
}
