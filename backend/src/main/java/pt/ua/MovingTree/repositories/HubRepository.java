package pt.ua.MovingTree.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Hub;

public interface HubRepository extends JpaRepository<Hub, Long> {
    Optional<Hub> findByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByIdAndMunicipality_Id(Long id, Long municipalityId);
}
