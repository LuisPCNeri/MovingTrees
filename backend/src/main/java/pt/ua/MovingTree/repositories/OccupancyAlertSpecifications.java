package pt.ua.MovingTree.repositories;

import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import org.springframework.data.jpa.domain.Specification;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;

public final class OccupancyAlertSpecifications {
    private OccupancyAlertSpecifications() {
    }

    public static Specification<OccupancyAlert> forListing(
            Long municipalityId, Long hubId, OccupancyLimitType limitType, Boolean active) {
        return (root, query, criteriaBuilder) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(criteriaBuilder.equal(
                    root.get("hub").get("municipality").get("id"), municipalityId));
            if (hubId != null) {
                predicates.add(criteriaBuilder.equal(root.get("hub").get("id"), hubId));
            }
            if (limitType != null) {
                predicates.add(criteriaBuilder.equal(root.get("limitType"), limitType));
            }
            if (active != null) {
                predicates.add(active
                        ? criteriaBuilder.isNull(root.get("clearedAt"))
                        : criteriaBuilder.isNotNull(root.get("clearedAt")));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
