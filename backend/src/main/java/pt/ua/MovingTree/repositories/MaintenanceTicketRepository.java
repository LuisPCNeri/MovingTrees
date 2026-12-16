package pt.ua.MovingTree.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.entities.MaintenanceTicket;

public interface MaintenanceTicketRepository
        extends JpaRepository<MaintenanceTicket, Long>, JpaSpecificationExecutor<MaintenanceTicket> {
    @Override
    @EntityGraph(attributePaths = {"vehicle", "assignee", "reporter"})
    Page<MaintenanceTicket> findAll(Specification<MaintenanceTicket> specification, Pageable pageable);

    @EntityGraph(attributePaths = {"vehicle", "assignee", "reporter"})
    Optional<MaintenanceTicket> findByIdAndMunicipality_Id(Long id, Long municipalityId);

    @EntityGraph(attributePaths = {"vehicle", "assignee"})
    Optional<MaintenanceTicket> findFirstByVehicle_IdAndTypeAndStatusNotOrderByIdAsc(
            Long vehicleId, String type, MaintenanceTicketStatus excludedStatus);

    @EntityGraph(attributePaths = {"vehicle", "vehicle.hub"})
    List<MaintenanceTicket> findAllByAssignee_IdAndMunicipality_IdAndStatusNot(
            Long assigneeId, Long municipalityId, MaintenanceTicketStatus excludedStatus);

    boolean existsByVehicle_IdAndStatusNot(Long vehicleId, MaintenanceTicketStatus excludedStatus);
}
