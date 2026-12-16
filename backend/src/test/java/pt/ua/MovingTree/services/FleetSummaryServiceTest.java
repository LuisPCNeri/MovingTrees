package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.FleetStatusCountResponse;
import pt.ua.MovingTree.dtos.FleetSummaryResponse;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleStatusCount;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class FleetSummaryServiceTest {
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private FleetSummaryService service;

    @Test
    @DisplayName("Aggregates counts and fills every missing status with zero in enum order")
    @Requirement("MT-32")
    void aggregatesCountsAndFillsMissingStatusesWithZero() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.countByStatus(10L, null, null)).thenReturn(List.of(
                new VehicleStatusCount(VehicleStatus.MAINTENANCE, 2L),
                new VehicleStatusCount(VehicleStatus.AVAILABLE, 3L)));

        FleetSummaryResponse response = service.summary(null, null, null);

        assertEquals(List.of(
                VehicleStatus.AVAILABLE,
                VehicleStatus.RESERVED,
                VehicleStatus.IN_USE,
                VehicleStatus.MAINTENANCE,
                VehicleStatus.OUT_OF_SERVICE),
                response.counts().stream().map(FleetStatusCountResponse::status).toList());
        assertEquals(List.of(3L, 0L, 0L, 2L, 0L),
                response.counts().stream().map(FleetStatusCountResponse::count).toList());
        verify(callerGuard).requireFleetOperator();
    }

    @Test
    @DisplayName("A status filter keeps all categories but zeroes the other counts")
    @Requirement("MT-32")
    void statusFilterKeepsAllCategoriesAndZeroesOtherCounts() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.countByStatus(10L, null, null)).thenReturn(List.of(
                new VehicleStatusCount(VehicleStatus.AVAILABLE, 4L),
                new VehicleStatusCount(VehicleStatus.RESERVED, 2L)));

        FleetSummaryResponse response = service.summary(null, VehicleStatus.AVAILABLE, null);

        assertEquals(List.of(4L, 0L, 0L, 0L, 0L),
                response.counts().stream().map(FleetStatusCountResponse::count).toList());
    }

    @Test
    @DisplayName("Returns all statuses with zero counts when the fleet has no vehicles")
    @Requirement("MT-32")
    void returnsAllStatusesWithZeroCountsWhenEmpty() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.countByStatus(10L, null, null)).thenReturn(List.of());

        FleetSummaryResponse response = service.summary(null, null, null);

        assertEquals(5, response.counts().size());
        assertEquals(List.of(0L, 0L, 0L, 0L, 0L),
                response.counts().stream().map(FleetStatusCountResponse::count).toList());
    }

    @Test
    @DisplayName("Passes the caller municipality and hub filter to the aggregation")
    void passesCallerMunicipalityAndHubFilterToAggregation() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(hubRepository.existsByIdAndMunicipality_Id(5L, 10L)).thenReturn(true);
        when(vehicleRepository.countByStatus(10L, 5L, null)).thenReturn(List.of(
                new VehicleStatusCount(VehicleStatus.IN_USE, 1L)));

        FleetSummaryResponse response = service.summary(5L, null, null);

        assertEquals(1L, response.counts().get(2).count());
        verify(vehicleRepository).countByStatus(10L, 5L, null);
    }

    @Test
    @DisplayName("Passes the activation filter to the aggregation")
    void passesActivationFilterToAggregation() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(vehicleRepository.countByStatus(10L, null, true)).thenReturn(List.of(
                new VehicleStatusCount(VehicleStatus.AVAILABLE, 1L)));

        FleetSummaryResponse response = service.summary(null, null, true);

        assertEquals(List.of(1L, 0L, 0L, 0L, 0L),
                response.counts().stream().map(FleetStatusCountResponse::count).toList());
        verify(vehicleRepository).countByStatus(10L, null, true);
    }

    @Test
    @DisplayName("Rejects a hub outside the caller's municipality before aggregating")
    void rejectsHubOutsideCallersMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(10L);
        when(hubRepository.existsByIdAndMunicipality_Id(99L, 10L)).thenReturn(false);

        InvalidVehicleAssignmentException exception = assertThrows(
                InvalidVehicleAssignmentException.class, () -> service.summary(99L, null, null));

        assertEquals("hubId", exception.getField());
        verifyNoInteractions(vehicleRepository);
    }
}
