package pt.ua.MovingTree.repositories;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.enums.TelemetryEventType;

public interface TelemetryEventRepository extends JpaRepository<TelemetryEventEntity, Long> {
    boolean existsByVehicle_IdAndTypeAndEventTime(
            Long vehicleId, TelemetryEventType type, Instant eventTime);

    @Query("""
            select event from TelemetryEventEntity event
            where event.vehicle.id = :vehicleId and event.type = 'GPS'
              and event.eventTime >= :start and event.eventTime <= :end
            order by event.eventTime asc, event.id asc
            """)
    java.util.List<TelemetryEventEntity> findGpsBetween(
            @Param("vehicleId") Long vehicleId,
            @Param("start") Instant start,
            @Param("end") Instant end);
}
