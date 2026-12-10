package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceTicketIntervention;

public interface MaintenanceTicketInterventionRepository
        extends JpaRepository<MaintenanceTicketIntervention, Long> {
    @EntityGraph(attributePaths = {"performedBy"})
    List<MaintenanceTicketIntervention> findByTicket_IdOrderByPerformedAtAscIdAsc(Long ticketId);

    @EntityGraph(attributePaths = {"performedBy", "ticket", "vehicle"})
    Page<MaintenanceTicketIntervention> findByVehicle_IdOrderByPerformedAtAscIdAsc(
            Long vehicleId, Pageable pageable);
}
