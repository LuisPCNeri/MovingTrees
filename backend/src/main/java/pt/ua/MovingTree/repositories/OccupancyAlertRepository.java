package pt.ua.MovingTree.repositories;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;

public interface OccupancyAlertRepository
        extends JpaRepository<OccupancyAlert, Long>, JpaSpecificationExecutor<OccupancyAlert> {
    Optional<OccupancyAlert> findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(
            Long hubId, OccupancyLimitType limitType);

    boolean existsByHub_IdAndLimitTypeAndClearedAtIsNull(Long hubId, OccupancyLimitType limitType);

    List<OccupancyAlert> findByHub_IdOrderByRaisedAtAscIdAsc(Long hubId);

    List<OccupancyAlert> findByHub_Municipality_IdAndClearedAtIsNull(Long municipalityId);
}
