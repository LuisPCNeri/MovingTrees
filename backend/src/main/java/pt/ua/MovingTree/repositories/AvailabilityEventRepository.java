package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.AvailabilityEvent;

public interface AvailabilityEventRepository extends JpaRepository<AvailabilityEvent, Long> {
    List<AvailabilityEvent> findByVehicle_IdOrderByOccurredAtAscIdAsc(Long vehicleId);
}
