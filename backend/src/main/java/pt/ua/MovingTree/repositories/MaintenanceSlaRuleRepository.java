package pt.ua.MovingTree.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.MaintenanceSlaRule;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;

public interface MaintenanceSlaRuleRepository extends JpaRepository<MaintenanceSlaRule, Long> {
    Optional<MaintenanceSlaRule> findByMunicipality_IdAndSeverity(
            Long municipalityId, MaintenanceTicketSeverity severity);
}
