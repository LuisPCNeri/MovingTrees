package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.dtos.TelemetryHistoryItem;
import pt.ua.MovingTree.dtos.TelemetryHistoryResponse;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidTelemetryRangeException;
import pt.ua.MovingTree.repositories.TelemetryHistoryRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class TelemetryHistoryServiceTest {
    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-01-01T01:00:00Z");

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private TelemetryHistoryRepository historyRepository;
    @Mock
    private CallerGuard callerGuard;

    @InjectMocks
    private TelemetryHistoryService service;

    @Test
    @DisplayName("Rejects a telemetry range whose end is not after its start")
    void rejectsInvalidRange() {
        assertThrows(InvalidTelemetryRangeException.class,
                () -> service.history(1L, TO, FROM, null, 0, 20));
        assertThrows(InvalidTelemetryRangeException.class,
                () -> service.history(1L, FROM, FROM, null, 0, 20));
    }

    @Test
    @DisplayName("Rejects invalid telemetry paging")
    void rejectsInvalidPaging() {
        assertThrows(InvalidPagingException.class,
                () -> service.history(1L, FROM, TO, null, -1, 20));
        assertThrows(InvalidPagingException.class,
                () -> service.history(1L, FROM, TO, null, 0, 101));
    }

    @Test
    @DisplayName("Returns raw events ordered as the repository provides them")
    void returnsRawEventsInOrder() {
        when(callerGuard.requireFleetOperator()).thenReturn(1L);
        when(vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(1L, 1L)).thenReturn(true);
        List<TelemetryHistoryItem> items = List.of(
                item(Instant.parse("2026-01-01T00:59:00Z")),
                item(Instant.parse("2026-01-01T00:58:00Z")));
        when(historyRepository.findEvents(1L, FROM, TO, null, 0, 20)).thenReturn(items);
        when(historyRepository.countEvents(1L, FROM, TO, null)).thenReturn(2L);

        TelemetryHistoryResponse response = service.history(1L, FROM, TO, null, 0, 20);

        assertFalse(response.aggregated());
        assertEquals(items, response.events().content());
        assertEquals(2, response.events().totalElements());
    }

    @Test
    @DisplayName("Uses hourly buckets for ranges longer than a day")
    void usesHourlyBucketForLongRange() {
        Instant to = FROM.plus(Duration.ofDays(2));
        when(callerGuard.requireFleetOperator()).thenReturn(1L);
        when(vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(1L, 1L)).thenReturn(true);
        when(historyRepository.findAggregated(1L, FROM, to, null, "1 hour", 0, 20))
                .thenReturn(List.of());
        when(historyRepository.countAggregated(1L, FROM, to, null, "1 hour")).thenReturn(48L);

        TelemetryHistoryResponse response = service.history(1L, FROM, to, null, 0, 20);

        assertTrue(response.aggregated());
        assertEquals("1 hour", response.bucketSize());
        assertEquals(48, response.events().totalElements());
        verify(historyRepository).findAggregated(1L, FROM, to, null, "1 hour", 0, 20);
    }

    private TelemetryHistoryItem item(Instant eventTime) {
        return new TelemetryHistoryItem(
                1L, TelemetryEventType.BATTERY, eventTime, eventTime.plusSeconds(1),
                Map.of("battery_level", 42.0), null, null, null, null, null);
    }
}
