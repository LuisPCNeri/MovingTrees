package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public final class MaintenanceTicketSpecifications {
    private MaintenanceTicketSpecifications() {
    }

    public static Specification<MaintenanceTicket> forMunicipality(
            Long municipalityId,
            MaintenanceTicketStatus status,
            MaintenanceTicketSeverity severity,
            Long vehicleId,
            Long assigneeId,
            Boolean overdue,
            Instant now) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("municipality").get("id"), municipalityId));
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (severity != null) {
                predicates.add(criteriaBuilder.equal(root.get("severity"), severity));
            }
            if (vehicleId != null) {
                predicates.add(criteriaBuilder.equal(root.get("vehicle").get("id"), vehicleId));
            }
            if (assigneeId != null) {
                predicates.add(criteriaBuilder.equal(root.get("assignee").get("id"), assigneeId));
            }
            if (Boolean.TRUE.equals(overdue)) {
                predicates.add(criteriaBuilder.lessThan(root.get("deadline"), now));
                predicates.add(criteriaBuilder.notEqual(root.get("status"), MaintenanceTicketStatus.CLOSED));
            } else if (Boolean.FALSE.equals(overdue)) {
                predicates.add(criteriaBuilder.or(
                        criteriaBuilder.greaterThanOrEqualTo(root.get("deadline"), now),
                        criteriaBuilder.equal(root.get("status"), MaintenanceTicketStatus.CLOSED)));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
