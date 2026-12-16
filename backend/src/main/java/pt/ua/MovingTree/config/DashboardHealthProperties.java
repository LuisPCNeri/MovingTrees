package pt.ua.MovingTree.config;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DashboardHealthProperties {
    private final Duration window;
    private final BigDecimal errorRateThresholdPercent;
    private final BigDecimal telemetryDelayThresholdSeconds;
    private final long schedulerDelayMs;

    public DashboardHealthProperties(
            @Value("${dashboard.health.window-seconds:300}") long windowSeconds,
            @Value("${dashboard.health.error-rate-threshold-percent:5.0}") BigDecimal errorRateThresholdPercent,
            @Value("${dashboard.health.telemetry-delay-threshold-seconds:60}") BigDecimal telemetryDelayThresholdSeconds,
            @Value("${dashboard.health.scheduler-delay-ms:60000}") long schedulerDelayMs) {
        this.window = Duration.ofSeconds(windowSeconds);
        this.errorRateThresholdPercent = errorRateThresholdPercent;
        this.telemetryDelayThresholdSeconds = telemetryDelayThresholdSeconds;
        this.schedulerDelayMs = schedulerDelayMs;
    }

    public Duration window() {
        return window;
    }

    public BigDecimal errorRateThresholdPercent() {
        return errorRateThresholdPercent;
    }

    public BigDecimal telemetryDelayThresholdSeconds() {
        return telemetryDelayThresholdSeconds;
    }

    public long schedulerDelayMs() {
        return schedulerDelayMs;
    }
}
