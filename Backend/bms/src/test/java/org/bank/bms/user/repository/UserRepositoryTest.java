package org.bank.bms.user.repository;

import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByEmail_returnsMatchingUser() {
        String uniqueSuffix = UUID.randomUUID().toString();
        String email = "email-" + uniqueSuffix + "@example.com";
        User user = userRepository.saveAndFlush(
                new User("subject-email-" + uniqueSuffix, email)
        );

        assertThat(userRepository.findByEmail(email))
                .contains(user);
    }

    @Test
    void findByKeycloakSubject_returnsMatchingUser() {
        String uniqueSuffix = UUID.randomUUID().toString();
        String subject = "subject-lookup-" + uniqueSuffix;
        User user = userRepository.saveAndFlush(
                new User(subject, "subject-" + uniqueSuffix + "@example.com")
        );

        assertThat(userRepository.findByKeycloakSubject(subject))
                .contains(user);
    }

    @Test
    void newUser_persistsDefaultsAndGeneratedFields() {
        String uniqueSuffix = UUID.randomUUID().toString();
        User user = userRepository.saveAndFlush(
                new User("subject-defaults-" + uniqueSuffix,
                        "defaults-" + uniqueSuffix + "@example.com")
        );

        assertThat(user.getId()).isNotNull();
        assertThat(user.getStatus()).isEqualTo("ACTIVE");
        assertThat(user.getRole()).isEqualTo("CUSTOMER");
        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();
    }
}
