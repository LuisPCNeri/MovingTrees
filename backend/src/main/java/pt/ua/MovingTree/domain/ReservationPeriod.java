package pt.ua.MovingTree.domain;

import java.time.Instant;

public record ReservationPeriod(Instant startAt, Instant endAt) {
    public ReservationPeriod {
        if (startAt == null || endAt == null || !startAt.isBefore(endAt)) {
            throw new IllegalArgumentException("Reservation startAt must be before endAt");
        }
    }

    public boolean overlaps(ReservationPeriod other) {
        return startAt.isBefore(other.endAt) && endAt.isAfter(other.startAt);
    }

    public boolean exceedsMaximumDuration(int maxDurationMinutes) {
        return endAt.isAfter(startAt.plusSeconds(maxDurationMinutes * 60L));
    }
}
