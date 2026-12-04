package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;

@Service
@Transactional
public class OccupancyAlertLifecycleService {
    private final OccupancyAlertRepository occupancyAlertRepository;

    public OccupancyAlertLifecycleService(
            OccupancyAlertRepository occupancyAlertRepository) {
        this.occupancyAlertRepository = occupancyAlertRepository;
    }

    public OccupancyAlert raise(Hub hub, OccupancyLimitType limitType, Instant raisedAt) {
        return occupancyAlertRepository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(hub.getId(), limitType)
                .orElseGet(() -> occupancyAlertRepository.save(
                        new OccupancyAlert(hub, limitType, raisedAt)));
    }

    public Optional<OccupancyAlert> clear(
            Hub hub, OccupancyLimitType limitType, Instant clearedAt) {
        Optional<OccupancyAlert> active = occupancyAlertRepository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(hub.getId(), limitType);
        active.ifPresent(alert -> {
            alert.clear(clearedAt);
            occupancyAlertRepository.save(alert);
        });
        return active;
    }

    public void synchronize(
            Hub hub, Optional<OccupancyLimitType> breachedLimit, Instant eventAt) {
        OccupancyLimitType currentBreach = breachedLimit.orElse(null);
        for (OccupancyLimitType limitType : OccupancyLimitType.values()) {
            if (limitType == currentBreach) {
                raise(hub, limitType, eventAt);
            } else {
                clear(hub, limitType, eventAt);
            }
        }
    }
}
