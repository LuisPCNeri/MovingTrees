package pt.ua.MovingTree.repositories;

import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Vehicle;

public interface VehicleRepository extends JpaRepository<Vehicle, Long> {
    boolean existsByVehicleType_Id(Long vehicleTypeId);
    boolean existsByUniqueSerial(String uniqueSerial);
}
