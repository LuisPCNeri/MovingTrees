package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.ReservationStatus;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @Query("""
            select count(r) > 0 from Reservation r
            where r.vehicle.id = :vehicleId
              and r.status in :statuses
              and r.startAt < :endAt
              and r.endAt > :startAt
            """)
    boolean existsOverlapping(
            @Param("vehicleId") Long vehicleId,
            @Param("startAt") Instant startAt,
            @Param("endAt") Instant endAt,
            @Param("statuses") List<ReservationStatus> statuses);

    @EntityGraph(attributePaths = "vehicle")
    @Query("""
            select r from Reservation r
            where r.status = 'CONFIRMED' and r.startAt <= :now and r.endAt > :now
            """)
    List<Reservation> findConfirmedInProgressAt(@Param("now") Instant now);

    @EntityGraph(attributePaths = "vehicle")
    @Query("""
            select r from Reservation r
            where r.status = 'CONFIRMED' and r.endAt <= :now
            """)
    List<Reservation> findConfirmedEndedAt(@Param("now") Instant now);
}
