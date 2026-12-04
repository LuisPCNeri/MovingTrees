package pt.ua.MovingTree.services;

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

    public HubOccupancyMonitor(
            OccupancyEvaluator occupancyEvaluator, HubRepository hubRepository) {
        this.occupancyEvaluator = occupancyEvaluator;
        this.hubRepository = hubRepository;
    }

    public Optional<OccupancyLimitType> recalculate(Hub hub) {
        long occupancy = hubRepository.countVehiclesByHubId(hub.getId());
        return occupancyEvaluator.evaluate(
                occupancy, hub.getMinOccupancy(), hub.getMaxOccupancy());
    }
}
