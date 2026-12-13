package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.domain.DashboardKpiCalculator;
import pt.ua.MovingTree.dtos.TripsPerDayResponse;
import pt.ua.MovingTree.repositories.DashboardDataRepository.RepairAggregate;
import pt.ua.MovingTree.repositories.DashboardDataRepository.ServiceAggregate;

@DisplayName("Dashboard KPI calculator tests")
class DashboardKpiCalculatorTest {
    private final DashboardKpiCalculator calculator = new DashboardKpiCalculator();

    @Test
    @DisplayName("Reports availability as not met when 85% is below the 90% target")
    void reportsAvailabilityTargetNotMet() {
        var response = calculator.calculate(
                new ServiceAggregate(1, BigDecimal.ZERO,
                        new BigDecimal("3060"), new BigDecimal("3600")),
                List.of(new TripsPerDayResponse(java.time.LocalDate.parse("2026-01-01"), 2)),
                90,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"));

        assertEquals(new BigDecimal("85.00"), response.availabilityPercent());
        assertFalse(response.availabilityTargetMet());
    }

    @Test
    @DisplayName("Returns zero utilization and undefined availability for an empty dataset")
    void handlesEmptyDatasetWithoutDivisionByZero() {
        var response = calculator.calculate(
                new ServiceAggregate(0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO),
                List.of(),
                90,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"));

        assertEquals(BigDecimal.ZERO, response.utilizationPercent());
        assertNull(response.availabilityPercent());
        assertNull(response.availabilityTargetMet());
        assertEquals(List.of(), response.tripsPerDay());
    }

    @Test
    @DisplayName("Returns zero utilization when the fleet has no trips")
    void handlesFleetWithoutTrips() {
        var response = calculator.calculate(
                new ServiceAggregate(3, BigDecimal.ZERO,
                        new BigDecimal("9000"), new BigDecimal("10800")),
                List.of(),
                90,
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-01T01:00:00Z"));

        assertEquals(new BigDecimal("0.00"), response.utilizationPercent());
    }

    @Test
    @DisplayName("Returns null average repair time when no closed repair is available")
    void returnsNullRepairTimeWithoutClosedTickets() {
        var response = calculator.repairTime(
                new RepairAggregate(0, null),
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-02T00:00:00Z"));

        assertNull(response.averageRepairTimeHours());
        assertEquals(0, response.closedTicketCount());
    }

    @Test
    @DisplayName("Maps the average duration and count of qualifying closed repairs")
    void mapsAverageRepairHours() {
        var response = calculator.repairTime(
                new RepairAggregate(2, new BigDecimal("18.125")),
                Instant.parse("2026-01-01T00:00:00Z"),
                Instant.parse("2026-01-02T00:00:00Z"));

        assertEquals(new BigDecimal("18.13"), response.averageRepairTimeHours());
        assertEquals(2, response.closedTicketCount());
    }
}
