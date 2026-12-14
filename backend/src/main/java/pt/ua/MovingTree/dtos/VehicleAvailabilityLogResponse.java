package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.AvailabilityEvent;
import pt.ua.MovingTree.enums.AvailabilityStatus;

public record VehicleAvailabilityLogResponse(
        Long id,
        AvailabilityStatus fromStatus,
        AvailabilityStatus toStatus,
        String reason,
        Instant occurredAt) {

    public static VehicleAvailabilityLogResponse from(AvailabilityEvent event) {
        return new VehicleAvailabilityLogResponse(
                event.getId(),
                event.getFromStatus(),
                event.getToStatus(),
                event.getReason(),
                event.getOccurredAt());
    }
}
