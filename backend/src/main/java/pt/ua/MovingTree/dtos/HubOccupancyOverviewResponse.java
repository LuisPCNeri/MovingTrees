package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;

public record HubOccupancyOverviewResponse(
        Long id,
        String name,
        String municipality,
        long occupancy,
        Integer minOccupancy,
        Integer maxOccupancy,
        ActiveAlert activeAlert) {
    public static HubOccupancyOverviewResponse from(
            HubOccupancyOverviewRow row, OccupancyAlert activeAlert) {
        return new HubOccupancyOverviewResponse(
                row.id(),
                row.name(),
                row.municipality(),
                row.occupancy(),
                row.minOccupancy(),
                row.maxOccupancy(),
                activeAlert == null ? null : ActiveAlert.from(activeAlert));
    }

    public record ActiveAlert(Long id, OccupancyLimitType limitType, Instant raisedAt) {
        public static ActiveAlert from(OccupancyAlert alert) {
            return new ActiveAlert(alert.getId(), alert.getLimitType(), alert.getRaisedAt());
        }
    }
}
