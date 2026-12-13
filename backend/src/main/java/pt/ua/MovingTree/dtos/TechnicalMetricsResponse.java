package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TechnicalMetricsResponse(
        Instant windowStart,
        Instant windowEnd,
        long requestCount,
        BigDecimal averageLatencyMs,
        BigDecimal p95LatencyMs,
        BigDecimal errorRatePercent,
        BigDecimal averageTelemetryDelaySeconds,
        BigDecimal errorRateThresholdPercent,
        BigDecimal telemetryDelayThresholdSeconds,
        boolean degraded,
        List<AlertSummary> activeAlerts) {
    public record AlertSummary(
            Long id,
            String component,
            BigDecimal thresholdValue,
            BigDecimal observedValue,
            Instant raisedAt) {
    }
}
