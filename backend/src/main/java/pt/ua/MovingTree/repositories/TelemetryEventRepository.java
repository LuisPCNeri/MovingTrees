package pt.ua.MovingTree.repositories;

import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.enums.TelemetryEventType;

public interface TelemetryEventRepository extends JpaRepository<TelemetryEventEntity, Long> {
    boolean existsByVehicle_IdAndTypeAndEventTime(
            Long vehicleId, TelemetryEventType type, Instant eventTime);
}
