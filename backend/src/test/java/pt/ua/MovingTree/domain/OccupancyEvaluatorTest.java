package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.enums.OccupancyLimitType;

@DisplayName("Occupancy evaluator tests")
class OccupancyEvaluatorTest {
    private final OccupancyEvaluator evaluator = new OccupancyEvaluator();

    @Test
    @DisplayName("Reports a minimum breach below the configured minimum")
    void reportsMinimumBreachBelowMinimum() {
        assertEquals(Optional.of(OccupancyLimitType.MINIMUM), evaluator.evaluate(1, 2, 5));
    }

    @Test
    @DisplayName("Accepts occupancy equal to the configured minimum")
    void acceptsOccupancyEqualToMinimum() {
        assertEquals(Optional.empty(), evaluator.evaluate(2, 2, 5));
    }

    @Test
    @DisplayName("Accepts occupancy equal to the configured maximum")
    void acceptsOccupancyEqualToMaximum() {
        assertEquals(Optional.empty(), evaluator.evaluate(5, 2, 5));
    }

    @Test
    @DisplayName("Reports a maximum breach above the configured maximum")
    void reportsMaximumBreachAboveMaximum() {
        assertEquals(Optional.of(OccupancyLimitType.MAXIMUM), evaluator.evaluate(6, 2, 5));
    }

    @Test
    @DisplayName("Accepts occupancy within the configured range")
    void acceptsOccupancyWithinRange() {
        assertEquals(Optional.empty(), evaluator.evaluate(3, 2, 5));
    }

    @Test
    @DisplayName("Ignores limits that are not configured")
    void ignoresUnconfiguredLimits() {
        assertEquals(Optional.empty(), evaluator.evaluate(100, null, null));
        assertEquals(Optional.empty(), evaluator.evaluate(1, null, 5));
        assertEquals(Optional.empty(), evaluator.evaluate(5, 2, null));
    }
}
