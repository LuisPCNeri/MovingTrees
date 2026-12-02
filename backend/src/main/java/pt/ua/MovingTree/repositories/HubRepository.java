package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.entities.Hub;

public interface HubRepository extends JpaRepository<Hub, Long> {
    @EntityGraph(attributePaths = "municipality")
    List<Hub> findAllByOrderByMunicipality_NameAscNameAsc();

    @EntityGraph(attributePaths = "municipality")
    List<Hub> findAllByMunicipality_IdOrderByNameAsc(Long municipalityId);

    Optional<Hub> findByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByNameAndMunicipality_Id(String name, Long municipalityId);
    boolean existsByNameAndMunicipality_IdAndIdNot(String name, Long municipalityId, Long id);

    @Query("select count(v) from Vehicle v where v.hub.id = :hubId")
    long countVehiclesByHubId(@Param("hubId") Long hubId);
}
