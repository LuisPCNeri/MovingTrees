package pt.ua.MovingTree.domain;

import org.springframework.stereotype.Component;
import pt.ua.MovingTree.enums.AvailabilityStatus;

@Component
public class BatteryRuleEvaluator {
    public BatteryRuleEvaluation evaluate(double readingPercent, int minimumPercent) {
        return evaluate(null, readingPercent, minimumPercent);
    }

    public BatteryRuleEvaluation evaluate(
            Double previousReadingPercent, double readingPercent, int minimumPercent) {
        validateReading(readingPercent, "readingPercent");
        validateMinimum(minimumPercent);
        if (previousReadingPercent != null) {
            validateReading(previousReadingPercent, "previousReadingPercent");
        }

        boolean belowMinimum = readingPercent < minimumPercent;
        boolean previouslyBelowMinimum =
                previousReadingPercent != null && previousReadingPercent < minimumPercent;

        AvailabilityStatus targetAvailability = null;
        if (belowMinimum && !previouslyBelowMinimum) {
            targetAvailability = AvailabilityStatus.UNAVAILABLE;
        } else if (!belowMinimum && previouslyBelowMinimum) {
            targetAvailability = AvailabilityStatus.AVAILABLE;
        }

        return new BatteryRuleEvaluation(
                readingPercent, minimumPercent, belowMinimum, targetAvailability);
    }

    public boolean isBelowMinimum(double readingPercent, int minimumPercent) {
        return evaluate(readingPercent, minimumPercent).belowMinimum();
    }

    private void validateReading(double readingPercent, String field) {
        if (!Double.isFinite(readingPercent) || readingPercent < 0 || readingPercent > 100) {
            throw new IllegalArgumentException(field + " must be between 0 and 100");
        }
    }

    private void validateMinimum(int minimumPercent) {
        if (minimumPercent < 0 || minimumPercent > 100) {
            throw new IllegalArgumentException("minimumPercent must be between 0 and 100");
        }
    }

    public record BatteryRuleEvaluation(
            double readingPercent,
            int minimumPercent,
            boolean belowMinimum,
            AvailabilityStatus targetAvailability) {

        public boolean changesAvailability() {
            return targetAvailability != null;
        }
    }
}
