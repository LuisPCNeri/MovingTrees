package pt.ua.MovingTree.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Trip;

public interface TripRepository extends JpaRepository<Trip, Long> {
    boolean existsByReservation_Id(Long reservationId);

    @EntityGraph(attributePaths = {"municipality", "reservation", "vehicle", "vehicle.vehicleType",
        "user", "originHub", "endHub"})
    Optional<Trip> findWithDetailsByIdAndMunicipality_Id(Long id, Long municipalityId);

    @EntityGraph(attributePaths = {"municipality", "reservation", "vehicle", "vehicle.vehicleType",
        "user", "originHub", "endHub"})
    Optional<Trip> findByReservation_Id(Long reservationId);
}
