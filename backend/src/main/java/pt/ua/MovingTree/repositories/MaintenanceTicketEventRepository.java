package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceTicketEvent;

public interface MaintenanceTicketEventRepository extends JpaRepository<MaintenanceTicketEvent, Long> {
    @EntityGraph(attributePaths = {"actor", "previousAssignee", "newAssignee"})
    List<MaintenanceTicketEvent> findByTicket_IdOrderByOccurredAtAscIdAsc(Long ticketId);
}
