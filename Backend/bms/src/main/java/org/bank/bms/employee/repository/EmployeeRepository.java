
package org.bank.bms.employee.repository;

import org.bank.bms.employee.entity.Employee;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmployeeRepository extends JpaRepository<Employee, UUID> {

    Optional<Employee> findByUserId(UUID userId);

    List<Employee> findAllByUser_IdIn(Collection<UUID> userIds);

    Optional<Employee> findByUser_KeycloakSubject(String keycloakSubject);

    Optional<Employee> findByEmployeeNumber(String employeeNumber);

    boolean existsByEmployeeNumber(String employeeNumber);

    Page<Employee> findAllByOrderByCreatedAtDesc(Pageable pageable);

    // Search by employee number.
    Page<Employee> findByEmployeeNumberContainingIgnoreCase(
            String employeeNumber,
            Pageable pageable
    );

    // Search by email.
    Page<Employee> findByUser_EmailContainingIgnoreCase(
            String email,
            Pageable pageable
    );

    // Search by first name.
    Page<Employee> findByFirstNameContainingIgnoreCase(
            String firstName,
            Pageable pageable
    );

    // Search by last name.
    Page<Employee> findByLastNameContainingIgnoreCase(
            String lastName,
            Pageable pageable
    );

    // Search across all employee fields.
    Page<Employee> findByEmployeeNumberContainingIgnoreCaseOrUser_EmailContainingIgnoreCaseOrFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrderByCreatedAtDesc(
            String employeeNumber,
            String email,
            String firstName,
            String lastName,
            Pageable pageable
    );

    long countByStatus(String status);
}
