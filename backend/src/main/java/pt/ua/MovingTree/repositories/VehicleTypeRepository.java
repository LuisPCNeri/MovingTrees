package pt.ua.MovingTree.repositories;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.VehicleType;

public interface VehicleTypeRepository extends JpaRepository<VehicleType, Long> {
    List<VehicleType> findAllByMunicipality_IdOrderByNameAsc(Long municipalityId);
}
