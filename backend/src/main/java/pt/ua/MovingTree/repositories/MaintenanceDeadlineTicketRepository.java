package pt.ua.MovingTree.repositories;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

public interface MaintenanceDeadlineTicketRepository extends JpaRepository<MaintenanceTicket, Long> {
    @EntityGraph(attributePaths = {"municipality", "vehicle"})
    List<MaintenanceTicket> findByStatusNotAndDeadlineLessThanEqualOrderByDeadlineAscIdAsc(
            MaintenanceTicketStatus excludedStatus, Instant deadline);
}
