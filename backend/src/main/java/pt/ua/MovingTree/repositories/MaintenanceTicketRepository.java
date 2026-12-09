package pt.ua.MovingTree.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceTicket;

public interface MaintenanceTicketRepository extends JpaRepository<MaintenanceTicket, Long> {
}
