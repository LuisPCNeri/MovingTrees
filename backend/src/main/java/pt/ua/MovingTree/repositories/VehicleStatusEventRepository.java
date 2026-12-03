package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.VehicleStatusEvent;

public interface VehicleStatusEventRepository extends JpaRepository<VehicleStatusEvent, Long> {
    List<VehicleStatusEvent> findByVehicle_IdOrderByOccurredAtAscIdAsc(Long vehicleId);

    Page<VehicleStatusEvent> findByVehicle_IdOrderByOccurredAtAscIdAsc(Long vehicleId, Pageable pageable);
}
