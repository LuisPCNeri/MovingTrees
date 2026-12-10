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
        return bookableInMunicipality(BookableVehicleFilter.forMunicipality(municipalityId));
    }

    public static Specification<Vehicle> bookableInMunicipality(BookableVehicleFilter filter) {
        if (filter == null) {
            throw new IllegalArgumentException("filter must not be null");
        }
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(criteriaBuilder.equal(root.get("municipality").get("id"), filter.municipalityId()));
            predicates.add(criteriaBuilder.isFalse(root.get("deleted")));
            predicates.add(criteriaBuilder.isTrue(root.get("active")));
            predicates.add(criteriaBuilder.equal(root.get("status"), VehicleStatus.AVAILABLE));
            predicates.add(criteriaBuilder.isFalse(root.get("pendingMaintenance")));
            predicates.add(criteriaBuilder.isNull(root.get("lastFaultType")));
            if (filter.hubId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("hub").get("id"), filter.hubId()));
            }
            if (filter.typeId() != null) {
                predicates.add(criteriaBuilder.equal(root.get("vehicleType").get("id"), filter.typeId()));
            }
            if (filter.minLoad() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.get("vehicleType").get("maxLoad"), filter.minLoad()));
            }
            if (filter.minAutonomy() != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.get("vehicleType").get("autonomy"), filter.minAutonomy()));
            }
            if (filter.minBatteryPercent() != null) {
                predicates.add(criteriaBuilder.isNotNull(root.get("batteryPercent")));
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.get("batteryPercent"), filter.minBatteryPercent()));
            }
            return criteriaBuilder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
