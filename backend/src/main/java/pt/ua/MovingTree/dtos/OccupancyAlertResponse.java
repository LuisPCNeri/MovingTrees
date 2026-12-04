package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;

public record OccupancyAlertResponse(
        Long id,
        HubSummary hub,
        OccupancyLimitType limitType,
        boolean active,
        Instant raisedAt,
        Instant clearedAt) {
    public static OccupancyAlertResponse from(OccupancyAlert alert) {
        return new OccupancyAlertResponse(
                alert.getId(),
                new HubSummary(alert.getHub().getId(), alert.getHub().getName()),
                alert.getLimitType(),
                alert.getClearedAt() == null,
                alert.getRaisedAt(),
                alert.getClearedAt());
    }

    public record HubSummary(Long id, String name) {
    }
}
