package pt.ua.MovingTree.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.dtos.DashboardKpisResponse;
import pt.ua.MovingTree.dtos.RepairTimeResponse;
import pt.ua.MovingTree.dtos.TripsPerDayResponse;
import pt.ua.MovingTree.repositories.DashboardDataRepository.RepairAggregate;
import pt.ua.MovingTree.repositories.DashboardDataRepository.ServiceAggregate;

@Component
public class DashboardKpiCalculator {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    public DashboardKpisResponse calculate(
            ServiceAggregate aggregate,
            List<TripsPerDayResponse> tripsPerDay,
            int availabilityTargetPercent,
            Instant from,
            Instant to) {
        BigDecimal periodSeconds = BigDecimal.valueOf(Duration.between(from, to).toMillis())
                .divide(BigDecimal.valueOf(1000), 6, RoundingMode.HALF_UP);
        BigDecimal fleetSeconds = periodSeconds.multiply(BigDecimal.valueOf(aggregate.activeVehicleCount()));
        BigDecimal utilization = percent(aggregate.tripSeconds(), fleetSeconds, BigDecimal.ZERO);
        BigDecimal availability = percent(
                aggregate.readyVehicleSeconds(), aggregate.observedVehicleSeconds(), null);
        Boolean targetMet = availability == null
                ? null
                : availability.compareTo(BigDecimal.valueOf(availabilityTargetPercent)) >= 0;
        return new DashboardKpisResponse(
                utilization,
                availability,
                availabilityTargetPercent,
                targetMet,
                List.copyOf(tripsPerDay),
                from,
                to);
    }

    public RepairTimeResponse repairTime(RepairAggregate aggregate, Instant from, Instant to) {
        BigDecimal averageHours = aggregate.averageHours() == null
                ? null
                : aggregate.averageHours().setScale(2, RoundingMode.HALF_UP);
        return new RepairTimeResponse(averageHours, aggregate.closedTicketCount(), from, to);
    }

    private BigDecimal percent(BigDecimal numerator, BigDecimal denominator, BigDecimal zeroValue) {
        if (denominator == null || denominator.signum() == 0) {
            return zeroValue;
        }
        return numerator.multiply(HUNDRED).divide(denominator, 2, RoundingMode.HALF_UP);
    }
}
