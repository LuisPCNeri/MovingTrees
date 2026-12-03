package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.VehicleStatusEvent;
import pt.ua.MovingTree.enums.VehicleStatus;

public record VehicleStatusHistoryResponse(
        Long id,
        VehicleStatus fromStatus,
        VehicleStatus toStatus,
        String reason,
        Instant occurredAt) {

    public static VehicleStatusHistoryResponse from(VehicleStatusEvent event) {
        return new VehicleStatusHistoryResponse(
                event.getId(),
                event.getFromStatus(),
                event.getToStatus(),
                event.getReason(),
                event.getOccurredAt());
    }
}
