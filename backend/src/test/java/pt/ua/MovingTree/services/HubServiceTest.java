package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.CreateHubRequest;
import pt.ua.MovingTree.dtos.HubDetailsResponse;
import pt.ua.MovingTree.dtos.HubOccupancyOverviewResponse;
import pt.ua.MovingTree.dtos.HubOccupancyOverviewRow;
import pt.ua.MovingTree.dtos.HubOccupancyRow;
import pt.ua.MovingTree.dtos.HubResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.DuplicateHubNameException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Hub service tests")
class HubServiceTest {
    @Mock
    private HubRepository hubRepository;
    @Mock
    private MunicipalityRepository municipalityRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private OccupancyAlertRepository occupancyAlertRepository;
    @Mock
    private CallerGuard callerGuard;
    @Mock
    private MunicipalRulesService municipalRulesService;
    @Mock
    private AvailabilityRecomputationService availabilityService;
    @InjectMocks
    private HubService service;

    @Test
    @DisplayName("Registers the hub in the municipality resolved from the caller session")
    @Requirement("MT-33")
    void registersHubInCallersMunicipality() {
        Municipality municipality = new Municipality("Caller municipality");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.existsByNameAndMunicipality_Id("Central", 42L)).thenReturn(false);
        when(municipalityRepository.getReferenceById(42L)).thenReturn(municipality);
        when(municipalRulesService.currentNow(eq(42L))).thenReturn(new MunicipalRuleVersion(
                municipality, 1, java.time.Instant.EPOCH, 120, 25, 15, null, null,
                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, 90));
        when(hubRepository.save(any(Hub.class))).thenAnswer(invocation -> {
            Hub hub = invocation.getArgument(0);
            ReflectionTestUtils.setField(hub, "id", 7L);
            return hub;
        });
        when(hubRepository.countVehiclesByHubId(7L)).thenReturn(0L);

        HubResponse response = service.register(new CreateHubRequest("Central", 38.7, -9.1, true));

        assertEquals("Caller municipality", response.municipality());
        assertEquals("Central", response.name());
        assertEquals(0, response.occupancy());
        verify(municipalityRepository).getReferenceById(42L);
        verify(hubRepository).save(any(Hub.class));
    }

    @Test
    @DisplayName("Rejects a duplicate name in the caller's municipality without saving")
    @Requirement("MT-33")
    void rejectsDuplicateNameInCallersMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.existsByNameAndMunicipality_Id("Central", 42L)).thenReturn(true);

        assertThrows(DuplicateHubNameException.class,
                () -> service.register(new CreateHubRequest("Central", 0.0, 0.0, true)));

        verify(municipalityRepository, never()).getReferenceById(any());
        verify(hubRepository, never()).save(any(Hub.class));
    }

    @Test
    @DisplayName("Maps count-query occupancy into municipality hub responses")
    void mapsOccupancyIntoHubResponses() {
        when(callerGuard.requireFleetOperatorOrFieldWorker())
                .thenReturn(new CallerGuard.CallerIdentity(42L, pt.ua.MovingTree.enums.AppUserRole.FLEET_OPERATOR, null));
        when(hubRepository.findAllWithOccupancyByMunicipalityId(42L)).thenReturn(List.of(
                new HubOccupancyRow(7L, "Central", 38.7, -9.1, true, "Caller municipality", 5L)));

        List<HubResponse> response = service.list();

        assertEquals(1, response.size());
        assertEquals(5L, response.getFirst().occupancy());
        assertEquals("Caller municipality", response.getFirst().municipality());
    }

    @Test
    @DisplayName("Allows active field worker to list hubs in own municipality")
    void listsHubsForFieldWorker() {
        when(callerGuard.requireFleetOperatorOrFieldWorker())
                .thenReturn(new CallerGuard.CallerIdentity(42L, pt.ua.MovingTree.enums.AppUserRole.FIELD_WORKER, 10L));
        when(hubRepository.findAllWithOccupancyByMunicipalityId(42L)).thenReturn(List.of(
                new HubOccupancyRow(7L, "Central", 38.7, -9.1, true, "Caller municipality", 2L)));

        List<HubResponse> response = service.list();

        assertEquals(1, response.size());
        assertEquals(2L, response.getFirst().occupancy());
        verify(hubRepository).findAllWithOccupancyByMunicipalityId(42L);
    }

    @Test
    @DisplayName("Rejects unauthorized caller when listing hubs")
    void rejectsUnauthorizedCallerOnList() {
        when(callerGuard.requireFleetOperatorOrFieldWorker())
                .thenThrow(new pt.ua.MovingTree.exceptions.ForbiddenOperationException("Forbidden"));

        assertThrows(pt.ua.MovingTree.exceptions.ForbiddenOperationException.class, () -> service.list());
        verifyNoInteractions(hubRepository);
    }

    @Test
    @DisplayName("Maps occupancy ranges and active alerts into overview responses")
    void mapsOccupancyOverviewWithActiveAlert() {
        Municipality municipality = new Municipality("Caller municipality");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        Hub hub = new Hub(municipality, "Central", 38.7, -9.1, true);
        ReflectionTestUtils.setField(hub, "id", 7L);
        OccupancyAlert alert = new OccupancyAlert(
                hub, OccupancyLimitType.MINIMUM, Instant.parse("2026-01-02T03:04:05Z"));
        ReflectionTestUtils.setField(alert, "id", 11L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.findOccupancyOverviewByMunicipalityId(42L))
                .thenReturn(List.of(new HubOccupancyOverviewRow(
                        7L, "Central", "Caller municipality", 1L, 2, 5)));
        when(occupancyAlertRepository.findByHub_Municipality_IdAndClearedAtIsNull(42L))
                .thenReturn(List.of(alert));

        List<HubOccupancyOverviewResponse> response = service.overview();

        assertEquals(1, response.size());
        assertEquals(1L, response.getFirst().occupancy());
        assertEquals(2, response.getFirst().minOccupancy());
        assertEquals(5, response.getFirst().maxOccupancy());
        assertEquals(11L, response.getFirst().activeAlert().id());
        assertEquals(OccupancyLimitType.MINIMUM, response.getFirst().activeAlert().limitType());
        assertEquals(
                Instant.parse("2026-01-02T03:04:05Z"),
                response.getFirst().activeAlert().raisedAt());
    }

    @Test
    @DisplayName("Maps a hub without configured limits and no active alert")
    void mapsOccupancyOverviewWithoutConfiguredLimits() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.findOccupancyOverviewByMunicipalityId(42L))
                .thenReturn(List.of(new HubOccupancyOverviewRow(
                        7L, "Central", "Caller municipality", 3L, null, null)));
        when(occupancyAlertRepository.findByHub_Municipality_IdAndClearedAtIsNull(42L))
                .thenReturn(List.of());

        List<HubOccupancyOverviewResponse> response = service.overview();

        assertEquals(3L, response.getFirst().occupancy());
        assertNull(response.getFirst().minOccupancy());
        assertNull(response.getFirst().maxOccupancy());
        assertNull(response.getFirst().activeAlert());
    }

    @Test
    @DisplayName("Maps hub details and assigned vehicles into the response")
    void mapsHubDetailsAndVehiclesIntoResponse() {
        Municipality municipality = new Municipality("Caller municipality");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        Hub hub = new Hub(municipality, "Central", 38.7, -9.1, true);
        ReflectionTestUtils.setField(hub, "id", 7L);
        VehicleType vehicleType = new VehicleType("E-Scooter", 500, 120, 80, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 3L);
        Vehicle vehicle = new Vehicle("VH-001", vehicleType, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 9L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.findByIdAndMunicipality_Id(7L, 42L)).thenReturn(java.util.Optional.of(hub));
        when(vehicleRepository.findAllByHub_IdAndMunicipality_IdAndDeletedFalseOrderByIdAsc(7L, 42L))
                .thenReturn(List.of(vehicle));
        when(hubRepository.countVehiclesByHubId(7L)).thenReturn(1L);

        HubDetailsResponse response = service.getById(7L);

        assertEquals(7L, response.id());
        assertEquals(1L, response.occupancy());
        assertEquals(1, response.vehicles().size());
        assertEquals("VH-001", response.vehicles().getFirst().uniqueSerial());
    }

    @Test
    @DisplayName("Updates editable hub fields without changing its municipality")
    @Requirement("MT-33")
    void updatesEditableFieldsAndPreservesMunicipality() {
        Municipality municipality = new Municipality("Caller municipality");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        Hub hub = new Hub(municipality, "Old name", 1.0, 2.0, false);
        ReflectionTestUtils.setField(hub, "id", 7L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.findByIdAndMunicipality_Id(7L, 42L)).thenReturn(java.util.Optional.of(hub));
        when(hubRepository.existsByNameAndMunicipality_IdAndIdNot("New name", 42L, 7L)).thenReturn(false);
        when(hubRepository.save(hub)).thenReturn(hub);
        when(hubRepository.countVehiclesByHubId(7L)).thenReturn(3L);

        HubResponse response = service.update(7L, new CreateHubRequest("New name", 38.7, -9.1, true));

        assertEquals("New name", response.name());
        assertEquals("Caller municipality", response.municipality());
        assertEquals(3L, response.occupancy());
        assertEquals(38.7, hub.getLatitude());
        assertEquals(-9.1, hub.getLongitude());
        assertEquals(true, hub.isGreenSpace());
    }

    @Test
    @DisplayName("Rejects a duplicate update name without modifying the hub")
    @Requirement("MT-33")
    void rejectsDuplicateUpdateName() {
        Municipality municipality = new Municipality("Caller municipality");
        Hub hub = new Hub(municipality, "Old name", 1.0, 2.0, false);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.findByIdAndMunicipality_Id(7L, 42L)).thenReturn(java.util.Optional.of(hub));
        when(hubRepository.existsByNameAndMunicipality_IdAndIdNot("Taken", 42L, 7L)).thenReturn(true);

        assertThrows(DuplicateHubNameException.class,
                () -> service.update(7L, new CreateHubRequest("Taken", 0.0, 0.0, true)));

        assertEquals("Old name", hub.getName());
        verify(hubRepository, never()).save(any(Hub.class));
    }

    @Test
    @DisplayName("Treats a hub outside the caller municipality as missing during update")
    void rejectsUpdateForForeignHub() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.findByIdAndMunicipality_Id(7L, 42L)).thenReturn(java.util.Optional.empty());

        assertThrows(pt.ua.MovingTree.exceptions.HubNotFoundException.class,
                () -> service.update(7L, new CreateHubRequest("New name", 0.0, 0.0, true)));

        verify(hubRepository, never()).save(any(Hub.class));
    }
}
