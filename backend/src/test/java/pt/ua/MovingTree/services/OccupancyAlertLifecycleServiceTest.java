package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Occupancy alert lifecycle service tests")
class OccupancyAlertLifecycleServiceTest {
    @Mock
    private OccupancyAlertRepository occupancyAlertRepository;
    @Mock
    private Hub hub;
    private OccupancyAlertLifecycleService service;

    @BeforeEach
    void setUp() {
        service = new OccupancyAlertLifecycleService(occupancyAlertRepository);
        when(hub.getId()).thenReturn(5L);
    }

    @Test
    @DisplayName("Does not raise a duplicate alert while one is already active")
    @Requirement("MT-34")
    void doesNotRaiseDuplicateAlertWhileOneIsAlreadyActive() {
        Instant raisedAt = Instant.parse("2026-01-01T10:00:00Z");
        OccupancyAlert active = new OccupancyAlert(hub, OccupancyLimitType.MINIMUM, raisedAt);
        when(occupancyAlertRepository.findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(
                5L, OccupancyLimitType.MINIMUM))
                .thenReturn(Optional.of(active));

        OccupancyAlert result = service.raise(
                hub, OccupancyLimitType.MINIMUM, raisedAt.plusSeconds(60));

        assertSame(active, result);
        assertEquals(raisedAt, result.getRaisedAt());
        verify(occupancyAlertRepository, never()).save(any(OccupancyAlert.class));
    }

    @Test
    @DisplayName("Clears the active alert when occupancy returns to the allowed range")
    @Requirement("MT-34")
    void clearsActiveAlertWhenOccupancyReturnsToAllowedRange() {
        Instant raisedAt = Instant.parse("2026-01-01T10:00:00Z");
        Instant clearedAt = Instant.parse("2026-01-01T11:00:00Z");
        OccupancyAlert active = new OccupancyAlert(hub, OccupancyLimitType.MINIMUM, raisedAt);
        when(occupancyAlertRepository.findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(
                5L, OccupancyLimitType.MINIMUM))
                .thenReturn(Optional.of(active));

        service.synchronize(hub, Optional.empty(), clearedAt);

        assertEquals(clearedAt, active.getClearedAt());
        verify(occupancyAlertRepository).save(active);
    }

    @Test
    @DisplayName("Records both breach and resolution timestamps")
    @Requirement("MT-34")
    void recordsBothBreachAndResolutionTimestamps() {
        Instant raisedAt = Instant.parse("2026-01-01T10:00:00Z");
        Instant clearedAt = Instant.parse("2026-01-01T11:00:00Z");
        when(occupancyAlertRepository.save(any(OccupancyAlert.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        OccupancyAlert alert = service.raise(hub, OccupancyLimitType.MINIMUM, raisedAt);

        assertEquals(raisedAt, alert.getRaisedAt());

        when(occupancyAlertRepository.findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(
                5L, OccupancyLimitType.MINIMUM))
                .thenReturn(Optional.of(alert));
        service.synchronize(hub, Optional.empty(), clearedAt);

        assertEquals(raisedAt, alert.getRaisedAt());
        assertEquals(clearedAt, alert.getClearedAt());
    }
}
