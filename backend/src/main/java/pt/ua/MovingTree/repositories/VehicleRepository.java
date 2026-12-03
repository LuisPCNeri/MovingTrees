package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import pt.ua.MovingTree.entities.Vehicle;

public interface VehicleRepository extends JpaRepository<Vehicle, Long>, JpaSpecificationExecutor<Vehicle> {
    @EntityGraph(attributePaths = {"municipality", "hub", "vehicleType"})
    List<Vehicle> findAllByOrderByUniqueSerialAsc();

    boolean existsByVehicleType_Id(Long vehicleTypeId);
    boolean existsByUniqueSerial(String uniqueSerial);
    boolean existsByUniqueSerialAndIdNot(String uniqueSerial, Long id);
    boolean existsByIdAndMunicipality_Id(Long id, Long municipalityId);
    Optional<Vehicle> findByIdAndMunicipality_IdAndDeletedFalse(Long id, Long municipalityId);
}
