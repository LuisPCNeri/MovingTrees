package pt.ua.MovingTree.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

public final class TelemetryDelayCalculator {
    private TelemetryDelayCalculator() {
    }

    public static BigDecimal delaySeconds(Instant eventTime, Instant receivedAt) {
        return BigDecimal.valueOf(Duration.between(eventTime, receivedAt).toNanos())
                .divide(BigDecimal.valueOf(1_000_000_000L), 3, RoundingMode.HALF_UP);
    }
}
