package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.ReservationEvent;
import pt.ua.MovingTree.enums.ReservationStatus;

class ReservationStatusHistoryResponseTest {
    @Test
    @DisplayName("Maps a reservation status event with its timestamp")
    void mapsReservationStatusEventWithTimestamp() {
        ReservationEvent event = new ReservationEvent(null, ReservationStatus.CANCELLED);
        ReflectionTestUtils.setField(event, "id", 7L);
        Instant occurredAt = Instant.parse("2026-01-01T08:00:00Z");
        ReflectionTestUtils.setField(event, "occurredAt", occurredAt);

        ReservationStatusHistoryResponse response = ReservationStatusHistoryResponse.from(event);

        assertEquals(7L, response.id());
        assertEquals(ReservationStatus.CANCELLED, response.status());
        assertEquals(occurredAt, response.occurredAt());
    }
}
