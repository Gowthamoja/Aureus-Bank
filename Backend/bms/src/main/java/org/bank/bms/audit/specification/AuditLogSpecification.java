package org.bank.bms.audit.specification;

import org.bank.bms.audit.entity.AuditLog;
import org.springframework.data.jpa.domain.Specification;

import java.time.OffsetDateTime;
import java.util.UUID;

public class AuditLogSpecification {

    private AuditLogSpecification() {
    }

    public static Specification<AuditLog> filterBy(
            String action,
            UUID actorUserId,
            String entityType,
            UUID entityId,
            OffsetDateTime startDate,
            OffsetDateTime endDate
    ) {

        return (root, query, criteriaBuilder) -> {

            var predicates = criteriaBuilder.conjunction();

            if (action != null && !action.isBlank()) {
                predicates = criteriaBuilder.and(
                        predicates,
                        criteriaBuilder.equal(
                                root.get("action"),
                                action.trim().toUpperCase()
                        )
                );
            }

            if (actorUserId != null) {
                predicates = criteriaBuilder.and(
                        predicates,
                        criteriaBuilder.equal(
                                root.get("actor").get("id"),
                                actorUserId
                        )
                );
            }

            if (entityType != null && !entityType.isBlank()) {
                predicates = criteriaBuilder.and(
                        predicates,
                        criteriaBuilder.equal(
                                root.get("entityType"),
                                entityType.trim().toUpperCase()
                        )
                );
            }

            if (entityId != null) {
                predicates = criteriaBuilder.and(
                        predicates,
                        criteriaBuilder.equal(
                                root.get("entityId"),
                                entityId
                        )
                );
            }

            if (startDate != null) {
                predicates = criteriaBuilder.and(
                        predicates,
                        criteriaBuilder.greaterThanOrEqualTo(
                                root.get("createdAt"),
                                startDate
                        )
                );
            }

            if (endDate != null) {
                predicates = criteriaBuilder.and(
                        predicates,
                        criteriaBuilder.lessThanOrEqualTo(
                                root.get("createdAt"),
                                endDate
                        )
                );
            }

            return predicates;
        };
    }
}