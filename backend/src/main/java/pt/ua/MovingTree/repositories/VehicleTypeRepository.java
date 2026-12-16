package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.VehicleType;

public interface VehicleTypeRepository extends JpaRepository<VehicleType, Long> {
    List<VehicleType> findAllByMunicipality_IdOrderByNameAsc(Long municipalityId);
    boolean existsByName(String name);
    boolean existsByNameAndIdNot(String name, Long id);
    Optional<VehicleType> findByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByIdAndMunicipality_Id(Long id, Long municipalityId);
}
