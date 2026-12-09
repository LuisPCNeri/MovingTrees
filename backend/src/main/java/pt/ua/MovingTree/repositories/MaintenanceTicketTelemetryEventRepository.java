package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceTicketTelemetryEvent;

public interface MaintenanceTicketTelemetryEventRepository
        extends JpaRepository<MaintenanceTicketTelemetryEvent, Long> {
    boolean existsByTelemetryEventIdAndTelemetryEventTime(Long telemetryEventId, Instant telemetryEventTime);

    @EntityGraph(attributePaths = "ticket")
    List<MaintenanceTicketTelemetryEvent> findByTicket_IdOrderByTelemetryEventTimeAscIdAsc(Long ticketId);
}
