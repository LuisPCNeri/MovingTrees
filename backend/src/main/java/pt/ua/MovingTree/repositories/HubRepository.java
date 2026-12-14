package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import pt.ua.MovingTree.dtos.HubOccupancyOverviewRow;
import pt.ua.MovingTree.dtos.HubOccupancyRow;
import pt.ua.MovingTree.entities.Hub;

public interface HubRepository extends JpaRepository<Hub, Long> {
    @EntityGraph(attributePaths = "municipality")
    List<Hub> findAllByOrderByMunicipality_NameAscNameAsc();

    @EntityGraph(attributePaths = "municipality")
    List<Hub> findAllByMunicipality_IdOrderByNameAsc(Long municipalityId);

    List<Hub> findAllByMunicipality_Id(Long municipalityId);

    @Query("""
            select new pt.ua.MovingTree.dtos.HubOccupancyRow(
                h.id, h.name, h.latitude, h.longitude, h.greenSpace, m.name, count(v.id))
            from Hub h
            join h.municipality m
            left join Vehicle v on v.hub = h and v.deleted = false
            where m.id = :municipalityId
            group by h.id, h.name, h.latitude, h.longitude, h.greenSpace, m.name
            order by h.name
            """)
    List<HubOccupancyRow> findAllWithOccupancyByMunicipalityId(@Param("municipalityId") Long municipalityId);

    @Query("""
            select new pt.ua.MovingTree.dtos.HubOccupancyOverviewRow(
                h.id, h.name, m.name, count(v.id), h.minOccupancy, h.maxOccupancy)
            from Hub h
            join h.municipality m
            left join Vehicle v on v.hub = h and v.deleted = false
            where m.id = :municipalityId
            group by h.id, h.name, m.name, h.minOccupancy, h.maxOccupancy
            order by h.name
            """)
    List<HubOccupancyOverviewRow> findOccupancyOverviewByMunicipalityId(
            @Param("municipalityId") Long municipalityId);

    Optional<Hub> findByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByNameAndMunicipality_Id(String name, Long municipalityId);
    boolean existsByNameAndMunicipality_IdAndIdNot(String name, Long municipalityId, Long id);

    @Query("select count(v) from Vehicle v where v.hub.id = :hubId and v.deleted = false")
    long countVehiclesByHubId(@Param("hubId") Long hubId);
}
