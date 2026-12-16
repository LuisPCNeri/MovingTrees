package pt.ua.MovingTree.enums;

import java.util.List;

public enum ReservationStatus {
    CONFIRMED,
    IN_PROGRESS,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    public static final List<ReservationStatus> ACTIVE_STATUSES =
            List.of(CONFIRMED, IN_PROGRESS);
}
