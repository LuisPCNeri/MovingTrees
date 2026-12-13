package pt.ua.MovingTree.dtos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record DashboardAlertDetailsResponse(
        Long id,
        String component,
        String status,
        BigDecimal thresholdValue,
        BigDecimal observedValue,
        Instant raisedAt,
        Instant lastCheckedAt,
        Instant recoveredAt,
        List<RecentApiErrorResponse> recentErrors) {
}
