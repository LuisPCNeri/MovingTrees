package pt.ua.MovingTree.repositories;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import pt.ua.MovingTree.entities.Vehicle;

public interface VehicleRepository extends JpaRepository<Vehicle, Long>, JpaSpecificationExecutor<Vehicle> {
    @EntityGraph(attributePaths = {"municipality", "hub", "vehicleType"})
    List<Vehicle> findAllByOrderByUniqueSerialAsc();

    @Query("""
            select new pt.ua.MovingTree.repositories.VehicleStatusCount(v.status, count(v))
            from Vehicle v
            where v.municipality.id = :municipalityId
              and v.deleted = false
              and (:hubId is null or v.hub.id = :hubId)
              and (:active is null or v.active = :active)
            group by v.status
            """)
    List<VehicleStatusCount> countByStatus(
            @Param("municipalityId") Long municipalityId,
            @Param("hubId") Long hubId,
            @Param("active") Boolean active);

    @EntityGraph(attributePaths = {"municipality", "hub", "vehicleType"})
    List<Vehicle> findAllByHub_IdAndMunicipality_IdAndDeletedFalseOrderByIdAsc(Long hubId, Long municipalityId);

    @EntityGraph(attributePaths = {"municipality", "hub", "vehicleType"})
    List<Vehicle> findAllByMunicipality_IdAndDeletedFalseOrderByUniqueSerialAsc(Long municipalityId);

    Optional<Vehicle> findByUniqueSerial(String uniqueSerial);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select v from Vehicle v
            where v.uniqueSerial = :uniqueSerial
            """)
    Optional<Vehicle> findForTelemetryProcessingByUniqueSerial(@Param("uniqueSerial") String uniqueSerial);

    boolean existsByVehicleType_Id(Long vehicleTypeId);
    boolean existsByUniqueSerial(String uniqueSerial);
    boolean existsByUniqueSerialAndIdNot(String uniqueSerial, Long id);
    boolean existsByIdAndMunicipality_Id(Long id, Long municipalityId);
    boolean existsByIdAndMunicipality_IdAndDeletedFalse(Long id, Long municipalityId);
    Optional<Vehicle> findByIdAndMunicipality_IdAndDeletedFalse(Long id, Long municipalityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select v from Vehicle v
            where v.id = :id
              and v.municipality.id = :municipalityId
              and v.deleted = false
            """)
    Optional<Vehicle> findForFleetMutation(
            @Param("id") Long id, @Param("municipalityId") Long municipalityId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select v from Vehicle v
            where v.id = :id
              and v.municipality.id = :municipalityId
              and v.deleted = false
            """)
    Optional<Vehicle> findForReservation(
            @Param("id") Long id, @Param("municipalityId") Long municipalityId);

    default List<Vehicle> findBookable(BookableVehicleFilter filter) {
        return findAll(
                VehicleSpecifications.bookableInMunicipality(filter),
                Sort.by("uniqueSerial").ascending());
    }
}
