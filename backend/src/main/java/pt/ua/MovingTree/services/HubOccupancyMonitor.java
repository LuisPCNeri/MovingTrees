package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import pt.ua.MovingTree.domain.OccupancyEvaluator;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.repositories.HubRepository;

@Service
public class HubOccupancyMonitor {
    private final OccupancyEvaluator occupancyEvaluator;
    private final HubRepository hubRepository;
    private final OccupancyAlertLifecycleService occupancyAlertLifecycleService;

    public HubOccupancyMonitor(
            OccupancyEvaluator occupancyEvaluator,
            HubRepository hubRepository,
            OccupancyAlertLifecycleService occupancyAlertLifecycleService) {
        this.occupancyEvaluator = occupancyEvaluator;
        this.hubRepository = hubRepository;
        this.occupancyAlertLifecycleService = occupancyAlertLifecycleService;
    }

    public Optional<OccupancyLimitType> recalculate(Hub hub) {
        long occupancy = hubRepository.countVehiclesByHubId(hub.getId());
        Optional<OccupancyLimitType> breachedLimit = occupancyEvaluator.evaluate(
                occupancy, hub.getMinOccupancy(), hub.getMaxOccupancy());
        occupancyAlertLifecycleService.synchronize(hub, breachedLimit, Instant.now());
        return breachedLimit;
    }
}

