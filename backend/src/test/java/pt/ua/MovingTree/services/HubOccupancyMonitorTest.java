package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import pt.ua.MovingTree.domain.OccupancyEvaluator;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.repositories.HubRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Hub occupancy monitor tests")
class HubOccupancyMonitorTest {
    @Mock
    private HubRepository hubRepository;
    @Mock
    private Hub municipalityAHub;
    @Mock
    private Hub municipalityBHub;
    @Mock
    private OccupancyAlertLifecycleService occupancyAlertLifecycleService;
    private HubOccupancyMonitor monitor;

    @BeforeEach
    void setUp() {
        monitor = new HubOccupancyMonitor(
                new OccupancyEvaluator(), hubRepository, occupancyAlertLifecycleService);
    }

    @Test
    @DisplayName("Uses each hub's configured limits independently")
    @Requirement("MT-34")
    void usesEachHubsConfiguredLimitsIndependently() {
        when(municipalityAHub.getId()).thenReturn(1L);
        when(municipalityAHub.getMinOccupancy()).thenReturn(5);
        when(municipalityAHub.getMaxOccupancy()).thenReturn(10);
        when(hubRepository.countVehiclesByHubId(1L)).thenReturn(4L);
        when(municipalityBHub.getId()).thenReturn(2L);
        when(municipalityBHub.getMinOccupancy()).thenReturn(0);
        when(municipalityBHub.getMaxOccupancy()).thenReturn(1);
        when(hubRepository.countVehiclesByHubId(2L)).thenReturn(2L);

        assertEquals(Optional.of(OccupancyLimitType.MINIMUM), monitor.recalculate(municipalityAHub));
        assertEquals(Optional.of(OccupancyLimitType.MAXIMUM), monitor.recalculate(municipalityBHub));
        verify(occupancyAlertLifecycleService).synchronize(
                eq(municipalityAHub), eq(Optional.of(OccupancyLimitType.MINIMUM)), any(Instant.class));
        verify(occupancyAlertLifecycleService).synchronize(
                eq(municipalityBHub), eq(Optional.of(OccupancyLimitType.MAXIMUM)), any(Instant.class));
    }

    @Test
    @DisplayName("Returns no breach when the hub has no configured limits")
    @Requirement("MT-34")
    void returnsNoBreachWithoutConfiguredLimits() {
        when(municipalityAHub.getId()).thenReturn(1L);
        when(municipalityAHub.getMinOccupancy()).thenReturn(null);
        when(municipalityAHub.getMaxOccupancy()).thenReturn(null);
        when(hubRepository.countVehiclesByHubId(1L)).thenReturn(100L);

        assertEquals(Optional.empty(), monitor.recalculate(municipalityAHub));
        verify(occupancyAlertLifecycleService).synchronize(
                eq(municipalityAHub), eq(Optional.empty()), any(Instant.class));
    }
}
