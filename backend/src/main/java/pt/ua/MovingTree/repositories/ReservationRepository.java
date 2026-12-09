package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.domain.ReservationPeriod;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.ReservationStatus;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "vehicle.hub"})
    @Query("""
            select r from Reservation r
            where r.municipality.id = :municipalityId
              and r.user.id = :userId
              and r.status in :statuses
              and r.endAt > :from
              and r.startAt < :to
              and (:hubId = -1 or r.vehicle.hub.id = :hubId)
            """)
    Page<Reservation> findTripsForCaller(
            @Param("municipalityId") Long municipalityId,
            @Param("userId") Long userId,
            @Param("statuses") List<ReservationStatus> statuses,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("hubId") Long hubId,
            Pageable pageable);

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

    @Query("""
            select count(r) > 0 from Reservation r
            where r.vehicle.id = :vehicleId
              and r.id <> :reservationId
              and r.status in :statuses
              and r.startAt <= :now
              and r.endAt > :now
            """)
    boolean existsActiveAtExcluding(
            @Param("vehicleId") Long vehicleId,
            @Param("reservationId") Long reservationId,
            @Param("now") Instant now,
            @Param("statuses") List<ReservationStatus> statuses);

    @EntityGraph(attributePaths = "vehicle")
    @Query("""
            select r from Reservation r
            where r.status = 'CONFIRMED' and r.startAt <= :now
            """)
    List<Reservation> findConfirmedStartedAtOrBefore(@Param("now") Instant now);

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

    @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "vehicle.hub", "user", "team"})
    Optional<Reservation> findWithDetailsByIdAndMunicipality_Id(Long id, Long municipalityId);

    @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "vehicle.hub", "user", "team"})
    @Query("""
            select r from Reservation r
            where r.municipality.id = :municipalityId
              and r.user.id = :userId
              and r.status in :statuses
              and r.endAt > :from
              and r.startAt < :to
            order by r.startAt desc, r.id desc
            """)
    Page<Reservation> findOwnForCaller(
            @Param("municipalityId") Long municipalityId,
            @Param("userId") Long userId,
            @Param("statuses") List<ReservationStatus> statuses,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    @EntityGraph(attributePaths = {"vehicle", "vehicle.vehicleType", "vehicle.hub", "user", "team"})
    @Query("""
            select r from Reservation r
            where r.municipality.id = :municipalityId
              and r.status in :statuses
              and r.endAt > :from
              and r.startAt < :to
            order by r.startAt desc, r.id desc
            """)
    Page<Reservation> findMunicipalityForCaller(
            @Param("municipalityId") Long municipalityId,
            @Param("statuses") List<ReservationStatus> statuses,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    @Query("""
            select new pt.ua.MovingTree.domain.ReservationPeriod(r.startAt, r.endAt)
            from Reservation r
            where r.vehicle.id = :vehicleId
              and r.status in :statuses
              and r.startAt < :to
              and r.endAt > :from
            order by r.startAt asc, r.endAt asc
            """)
    List<ReservationPeriod> findBookedPeriods(
            @Param("vehicleId") Long vehicleId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("statuses") List<ReservationStatus> statuses);
}
