package org.bank.bms.user.repository;

import org.bank.bms.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByKeycloakSubject(String keycloakSubject);

    long countByRole(String role);
}
