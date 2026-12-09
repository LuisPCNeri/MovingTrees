package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceTicketTelemetryEvent;

public interface MaintenanceTicketTelemetryEventRepository
        extends JpaRepository<MaintenanceTicketTelemetryEvent, Long> {
    boolean existsByTelemetryEventIdAndTelemetryEventTime(Long telemetryEventId, Instant telemetryEventTime);

    @EntityGraph(attributePaths = {"ticket", "ticket.vehicle"})
    Optional<MaintenanceTicketTelemetryEvent> findByTelemetryEventIdAndTelemetryEventTime(
            Long telemetryEventId, Instant telemetryEventTime);

    @EntityGraph(attributePaths = {"ticket", "ticket.vehicle"})
    List<MaintenanceTicketTelemetryEvent> findByTicket_IdOrderByTelemetryEventTimeAscIdAsc(Long ticketId);
}
