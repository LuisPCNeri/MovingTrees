package pt.ua.MovingTree.repositories;

import java.util.Optional;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "user", "originHub", "endHub", "reservation"})
    @org.springframework.data.jpa.repository.Query("""
            select trip from Trip trip
            where trip.municipality.id = :municipalityId
              and trip.user.id = :userId
              and (:status is null or trip.status = :status)
              and coalesce(trip.endedAt, trip.startedAt) >= :from
              and trip.startedAt < :to
              and (:hubId = -1 or coalesce(trip.endHub.id, trip.originHub.id) = :hubId)
            """)
    Page<Trip> findForCaller(
            @org.springframework.data.repository.query.Param("municipalityId") Long municipalityId,
            @org.springframework.data.repository.query.Param("userId") Long userId,
            @org.springframework.data.repository.query.Param("status") pt.ua.MovingTree.enums.TripStatus status,
            @org.springframework.data.repository.query.Param("from") Instant from,
            @org.springframework.data.repository.query.Param("to") Instant to,
            @org.springframework.data.repository.query.Param("hubId") Long hubId,
            Pageable pageable);
}
