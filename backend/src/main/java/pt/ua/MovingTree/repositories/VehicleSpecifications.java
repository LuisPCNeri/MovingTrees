package pt.ua.MovingTree.repositories;

import java.util.ArrayList;
import java.util.List;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.VehicleStatus;

public final class VehicleSpecifications {
    private VehicleSpecifications() {
    }

    public static Specification<Vehicle> inMunicipality(
            Long municipalityId, VehicleStatus status, Long hubId, Long typeId) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("municipality").get("id"), municipalityId));
            predicates.add(criteriaBuilder.isFalse(root.get("deleted")));
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (hubId != null) {
                predicates.add(criteriaBuilder.equal(root.get("hub").get("id"), hubId));
            }
            if (typeId != null) {
                predicates.add(criteriaBuilder.equal(root.get("vehicleType").get("id"), typeId));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }

    public static Specification<Vehicle> bookableInMunicipality(Long municipalityId) {
        return (root, query, criteriaBuilder) -> criteriaBuilder.and(
                criteriaBuilder.equal(root.get("municipality").get("id"), municipalityId),
                criteriaBuilder.isFalse(root.get("deleted")),
                criteriaBuilder.isTrue(root.get("active")),
                criteriaBuilder.equal(root.get("status"), VehicleStatus.AVAILABLE));
    }
}
