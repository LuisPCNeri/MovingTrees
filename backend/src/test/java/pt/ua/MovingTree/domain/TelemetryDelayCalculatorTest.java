package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("Telemetry delay calculator tests")
class TelemetryDelayCalculatorTest {
    @Test
    @DisplayName("Calculates telemetry reception delay from event and received timestamps")
    void calculatesReceptionDelay() {
        assertEquals(new BigDecimal("2.500"), TelemetryDelayCalculator.delaySeconds(
                Instant.parse("2026-04-01T10:00:00Z"),
                Instant.parse("2026-04-01T10:00:02.500Z")));
    }
}
