package pt.ua.MovingTree.domain;

import java.util.Optional;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.OccupancyLimitType;

@Component
public class OccupancyEvaluator {
    public Optional<OccupancyLimitType> evaluate(
            long occupancy, Integer minimum, Integer maximum) {
        if (minimum != null && occupancy < minimum) {
            return Optional.of(OccupancyLimitType.MINIMUM);
        }
        if (maximum != null && occupancy > maximum) {
            return Optional.of(OccupancyLimitType.MAXIMUM);
        }
        return Optional.empty();
    }
}
