package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record DashboardKpisResponse(
        BigDecimal utilizationPercent,
        BigDecimal availabilityPercent,
        int availabilityTargetPercent,
        Boolean availabilityTargetMet,
        List<TripsPerDayResponse> tripsPerDay,
        Instant from,
        Instant to) {
}
