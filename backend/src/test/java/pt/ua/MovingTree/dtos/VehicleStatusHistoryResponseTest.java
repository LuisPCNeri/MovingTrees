package pt.ua.MovingTree.dtos;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.VehicleStatusEvent;
import pt.ua.MovingTree.enums.VehicleStatus;

class VehicleStatusHistoryResponseTest {
    @Test
    @DisplayName("Maps a status event including the initial null source status")
    void mapsStatusEventIncludingInitialNullSourceStatus() {
        VehicleStatusEvent event = new VehicleStatusEvent(null, null, VehicleStatus.AVAILABLE, "Vehicle registered");
        ReflectionTestUtils.setField(event, "id", 7L);
        Instant occurredAt = Instant.parse("2026-01-01T08:00:00Z");
        ReflectionTestUtils.setField(event, "occurredAt", occurredAt);

        VehicleStatusHistoryResponse response = VehicleStatusHistoryResponse.from(event);

        assertEquals(7L, response.id());
        assertNull(response.fromStatus());
        assertEquals(VehicleStatus.AVAILABLE, response.toStatus());
        assertEquals("Vehicle registered", response.reason());
        assertEquals(occurredAt, response.occurredAt());
    }
}
