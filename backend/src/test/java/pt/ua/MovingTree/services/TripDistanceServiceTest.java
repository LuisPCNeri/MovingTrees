package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.repositories.TelemetryEventRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Trip distance unit tests")
class TripDistanceServiceTest {
    @Mock
    private TelemetryEventRepository eventRepository;

    @Test
    @DisplayName("Returns zero distance when fewer than two GPS samples exist")
    void returnsZeroWhenGpsSamplesAreInsufficient() {
        when(eventRepository.findGpsBetween(1L, Instant.EPOCH, Instant.EPOCH.plusSeconds(60)))
                .thenReturn(List.of());

        assertEquals(0, new TripDistanceService(eventRepository)
                .distanceKm(1L, Instant.EPOCH, Instant.EPOCH.plusSeconds(60)).signum());
    }

    @Test
    @DisplayName("Sums the distance between consecutive GPS samples")
    void sumsConsecutiveGpsDistances() {
        when(eventRepository.findGpsBetween(1L, Instant.EPOCH, Instant.EPOCH.plusSeconds(60)))
                .thenReturn(List.of(event(0.0, 0.0), event(0.0, 1.0)));

        assertEquals("111.195", new TripDistanceService(eventRepository)
                .distanceKm(1L, Instant.EPOCH, Instant.EPOCH.plusSeconds(60)).toPlainString());
    }

    private TelemetryEventEntity event(double latitude, double longitude) {
        var municipality = new pt.ua.MovingTree.entities.Municipality("test-" + latitude + "-" + longitude);
        var type = new pt.ua.MovingTree.entities.VehicleType("type", 500, 100, 50, municipality);
        var hub = new pt.ua.MovingTree.entities.Hub(municipality, "hub", 0, 0);
        var vehicle = new pt.ua.MovingTree.entities.Vehicle("serial", type, hub,
                pt.ua.MovingTree.enums.VehicleStatus.IN_USE, municipality);
        return new TelemetryEventEntity(vehicle, municipality, pt.ua.MovingTree.enums.TelemetryEventType.GPS,
                Map.of("latitude", latitude, "longitude", longitude), Instant.EPOCH, Instant.EPOCH);
    }
}
