package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.config.DashboardHealthProperties;
import pt.ua.MovingTree.domain.DashboardTechnicalCalculator;
import pt.ua.MovingTree.dtos.TechnicalMetricsResponse;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository.TechnicalSample;

@DisplayName("Dashboard technical metrics calculator tests")
class DashboardTechnicalCalculatorTest {
    @Test
    @DisplayName("Maps technical aggregates and municipality alert summaries")
    void mapsTechnicalAggregates() {
        Instant from = Instant.parse("2026-04-01T10:00:00Z");
        Instant to = from.plusSeconds(300);
        var properties = new DashboardHealthProperties(
                300, new BigDecimal("5.0"), new BigDecimal("60"), 60_000);

        TechnicalMetricsResponse response = DashboardTechnicalCalculator.calculate(
                from, to,
                new TechnicalSample(20, new BigDecimal("12.345"), new BigDecimal("60.50"),
                        new BigDecimal("5.00"), new BigDecimal("30.0")),
                properties,
                List.of(new TechnicalMetricsResponse.AlertSummary(
                        9L, "API", new BigDecimal("5"), new BigDecimal("5.00"), from)));

        assertEquals(20, response.requestCount());
        assertEquals(new BigDecimal("12.35"), response.averageLatencyMs());
        assertEquals(new BigDecimal("60.50"), response.p95LatencyMs());
        assertEquals(new BigDecimal("5.00"), response.errorRatePercent());
        assertEquals(new BigDecimal("30.00"), response.averageTelemetryDelaySeconds());
        assertEquals(true, response.degraded());
        assertEquals(1, response.activeAlerts().size());
    }
}
