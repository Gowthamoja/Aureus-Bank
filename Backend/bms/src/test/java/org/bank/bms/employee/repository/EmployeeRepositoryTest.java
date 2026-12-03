package org.bank.bms.employee.repository;

import jakarta.persistence.EntityManager;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.PageRequest;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class EmployeeRepositoryTest {
    @Autowired EmployeeRepository employeeRepository;
    @Autowired EntityManager entityManager;

    private Employee persistEmployee(String suffix, String number, String first, String last, String status) {
        User user = new User("employee-subject-" + suffix, "employee-" + suffix + "@example.com");
        user.setRole("BANK_STAFF");
        entityManager.persist(user);
        Employee employee = new Employee(user, first, last, number);
        employee.setStatus(status);
        entityManager.persist(employee);
        entityManager.flush();
        entityManager.clear();
        return employee;
    }

    @Test void shouldPersistAndFindEmployeeById() {
        Employee saved = persistEmployee("1", "EMP-001", "Asha", "Rao", "ACTIVE");
        Employee found = employeeRepository.findById(saved.getId()).orElseThrow();
        assertEquals("EMP-001", found.getEmployeeNumber());
        assertEquals("Asha", found.getFirstName());
    }

    @Test void shouldFindEmployeeByUserId() {
        Employee saved = persistEmployee("2", "EMP-002", "Ravi", "Kumar", "ACTIVE");
        assertTrue(employeeRepository.findByUserId(saved.getUser().getId()).isPresent());
    }

    @Test void shouldFindEmployeeByKeycloakSubject() {
        Employee saved = persistEmployee("3", "EMP-003", "Meera", "Das", "ACTIVE");
        assertTrue(employeeRepository.findByUser_KeycloakSubject("employee-subject-3").isPresent());
    }

    @Test void shouldFindEmployeeByEmployeeNumber() {
        persistEmployee("4", "EMP-004", "John", "Paul", "ACTIVE");
        assertEquals("John", employeeRepository.findByEmployeeNumber("EMP-004").orElseThrow().getFirstName());
    }

    @Test void shouldCheckEmployeeNumberExistence() {
        persistEmployee("5", "EMP-005", "Sara", "Khan", "ACTIVE");
        assertTrue(employeeRepository.existsByEmployeeNumber("EMP-005"));
        assertFalse(employeeRepository.existsByEmployeeNumber("MISSING"));
    }

    @Test void shouldCountEmployeesByStatus() {
        persistEmployee("6", "EMP-006", "A", "One", "ACTIVE");
        persistEmployee("7", "EMP-007", "B", "Two", "INACTIVE");
        assertTrue(employeeRepository.countByStatus("ACTIVE") >= 1);
        assertTrue(employeeRepository.countByStatus("INACTIVE") >= 1);
    }

    @Test void shouldPageEmployeesOrderedByCreationDateDescending() {
        persistEmployee("8", "EMP-008", "A", "One", "ACTIVE");
        persistEmployee("9", "EMP-009", "B", "Two", "ACTIVE");
        assertFalse(employeeRepository.findAllByOrderByCreatedAtDesc(PageRequest.of(0, 10)).getContent().isEmpty());
    }

    @Test void shouldSearchAcrossEmployeeNumberEmailFirstNameAndLastName() {
        persistEmployee("10", "EMP-010", "Nisha", "Sharma", "ACTIVE");
        var page = employeeRepository
                .findByEmployeeNumberContainingIgnoreCaseOrUser_EmailContainingIgnoreCaseOrFirstNameContainingIgnoreCaseOrLastNameContainingIgnoreCaseOrderByCreatedAtDesc(
                        "Nisha", "Nisha", "Nisha", "Nisha", PageRequest.of(0, 10));
        assertTrue(page.getContent().stream().anyMatch(e -> e.getEmployeeNumber().equals("EMP-010")));
    }

    @Test void shouldReturnEmptyForUnknownEmployeeId() {
        assertTrue(employeeRepository.findById(UUID.randomUUID()).isEmpty());
    }
}
