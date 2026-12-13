package pt.ua.MovingTree.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import pt.ua.MovingTree.config.DashboardHealthProperties;
import pt.ua.MovingTree.dtos.TechnicalMetricsResponse;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository.TechnicalSample;

public final class DashboardTechnicalCalculator {
    private DashboardTechnicalCalculator() {
    }

    public static TechnicalMetricsResponse calculate(
            Instant from,
            Instant to,
            TechnicalSample metrics,
            DashboardHealthProperties properties,
            List<TechnicalMetricsResponse.AlertSummary> activeAlerts) {
        return new TechnicalMetricsResponse(
                from,
                to,
                metrics.requestCount(),
                scale(metrics.averageLatencyMs()),
                scale(metrics.p95LatencyMs()),
                scale(metrics.errorRatePercent()),
                scale(metrics.averageTelemetryDelaySeconds()),
                properties.errorRateThresholdPercent(),
                properties.telemetryDelayThresholdSeconds(),
                !activeAlerts.isEmpty(),
                List.copyOf(activeAlerts));
    }

    private static BigDecimal scale(BigDecimal value) {
        return value == null ? null : value.setScale(2, RoundingMode.HALF_UP);
    }
}
