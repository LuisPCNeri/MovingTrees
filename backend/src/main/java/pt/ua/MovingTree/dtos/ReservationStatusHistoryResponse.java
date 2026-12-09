package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.ReservationEvent;
import pt.ua.MovingTree.enums.ReservationStatus;

public record ReservationStatusHistoryResponse(
        Long id,
        ReservationStatus status,
        Instant occurredAt) {

    public static ReservationStatusHistoryResponse from(ReservationEvent event) {
        return new ReservationStatusHistoryResponse(
                event.getId(),
                event.getStatus(),
                event.getOccurredAt());
    }
}
