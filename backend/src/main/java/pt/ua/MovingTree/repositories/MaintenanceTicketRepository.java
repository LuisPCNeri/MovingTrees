package pt.ua.MovingTree.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import pt.ua.MovingTree.entities.MaintenanceTicket;

public interface MaintenanceTicketRepository
        extends JpaRepository<MaintenanceTicket, Long>, JpaSpecificationExecutor<MaintenanceTicket> {
    @Override
    @EntityGraph(attributePaths = {"vehicle", "assignee"})
    Page<MaintenanceTicket> findAll(Specification<MaintenanceTicket> specification, Pageable pageable);
}
