package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.BookableVehicleResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.BookableVehicleFilter;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Hub bookable vehicles service unit tests")
class HubBookableVehiclesServiceTest {
    private static final long MUNICIPALITY_ID = 1L;
    private static final long USER_ID = 10L;
    private static final long TEAM_ID = 20L;
    private static final long HUB_ID = 30L;
    private static final long EBIKE_TYPE_ID = 40L;
    private static final long CARGO_TYPE_ID = 41L;
    private static final long TRICYCLE_TYPE_ID = 42L;

    @Mock
    private CallerGuard callerGuard;
    @Mock
    private AppUserRepository userRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private TeamVehicleTypeRestrictionRepository restrictionRepository;

    private HubBookableVehiclesService service;
    private Municipality municipality;
    private Team team;
    private AppUser fieldWorker;
    private Hub hub;
    private VehicleType eBikeType;
    private VehicleType cargoBikeType;
    private VehicleType tricycleType;

    @BeforeEach
    void setUp() {
        service = new HubBookableVehiclesService(
                callerGuard,
                userRepository,
                hubRepository,
                vehicleTypeRepository,
                vehicleRepository,
                restrictionRepository);

        municipality = new Municipality("Aveiro");
        ReflectionTestUtils.setField(municipality, "id", MUNICIPALITY_ID);
        municipality.updateReservationRules(120, 25, 15);

        team = new Team(municipality, "Green Maintenance");
        ReflectionTestUtils.setField(team, "id", TEAM_ID);

        fieldWorker = new AppUser(
                municipality, team, "Paulo", "paulo", "hash", AppUserRole.FIELD_WORKER);
        fieldWorker.changeStatus(AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(fieldWorker, "id", USER_ID);

        hub = new Hub(municipality, "Parque Central", 40.64, -8.65, true);
        ReflectionTestUtils.setField(hub, "id", HUB_ID);

        eBikeType = new VehicleType("E-Bike", 500, 15, 40, municipality);
        ReflectionTestUtils.setField(eBikeType, "id", EBIKE_TYPE_ID);

        cargoBikeType = new VehicleType("Cargo Bike", 750, 60, 48, municipality);
        ReflectionTestUtils.setField(cargoBikeType, "id", CARGO_TYPE_ID);

        tricycleType = new VehicleType("Tricycle", 900, 80, 35, municipality);
        ReflectionTestUtils.setField(tricycleType, "id", TRICYCLE_TYPE_ID);

        lenient().when(callerGuard.requireFieldWorkerAccess()).thenReturn(MUNICIPALITY_ID);
        lenient().when(callerGuard.requireCallerUserId()).thenReturn(USER_ID);
        lenient().when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(Optional.of(fieldWorker));
        lenient().when(hubRepository.findByIdAndMunicipality_Id(HUB_ID, MUNICIPALITY_ID))
                .thenReturn(Optional.of(hub));
        lenient().when(restrictionRepository.findRestrictedVehicleTypeIds(MUNICIPALITY_ID, TEAM_ID))
                .thenReturn(Set.of());
    }

    @Test
    @DisplayName("Excludes vehicles below municipal minimum battery, pending maintenance, deactivated, and restricted types")
    void excludesUnsuitableAndRestrictedVehicles() {
        Vehicle validEBike = vehicle(101L, "EB-80", eBikeType, VehicleStatus.AVAILABLE, true, false, 80.0, false);
        Vehicle boundaryCargo = vehicle(102L, "CB-25", cargoBikeType, VehicleStatus.AVAILABLE, true, false, 25.0, false);
        Vehicle lowBattery = vehicle(103L, "EB-18", eBikeType, VehicleStatus.AVAILABLE, true, false, 18.0, false);
        Vehicle noBattery = vehicle(104L, "EB-NULL", eBikeType, VehicleStatus.AVAILABLE, true, false, null, false);
        Vehicle pendingMaint = vehicle(105L, "CB-MAINT-FLAG", cargoBikeType, VehicleStatus.AVAILABLE, true, false, 90.0, true);
        Vehicle maintStatus = vehicle(106L, "CB-MAINT-STATUS", cargoBikeType, VehicleStatus.MAINTENANCE, true, false, 90.0, false);
        Vehicle deactivated = vehicle(107L, "EB-DEACT", eBikeType, VehicleStatus.AVAILABLE, false, false, 90.0, false);
        Vehicle deleted = vehicle(108L, "EB-DEL", eBikeType, VehicleStatus.AVAILABLE, true, true, 90.0, false);
        Vehicle restrictedTricycle = vehicle(109L, "TR-REST", tricycleType, VehicleStatus.AVAILABLE, true, false, 95.0, false);

        when(restrictionRepository.findRestrictedVehicleTypeIds(MUNICIPALITY_ID, TEAM_ID))
                .thenReturn(Set.of(TRICYCLE_TYPE_ID));
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, null, null, 25.0)))
                .thenReturn(List.of(
                        validEBike, boundaryCargo, lowBattery, noBattery,
                        pendingMaint, maintStatus, deactivated, deleted, restrictedTricycle));

        List<BookableVehicleResponse> result = service.browseAvailableVehicles(HUB_ID, null, null, null);

        assertEquals(List.of("EB-80", "CB-25"),
                result.stream().map(BookableVehicleResponse::uniqueSerial).toList());
        assertEquals(80.0, result.get(0).batteryPercent());
        assertEquals(VehicleStatus.AVAILABLE, result.get(0).status());
        assertEquals(true, result.get(0).available());
        assertEquals(15, result.get(0).type().maxLoad());
        assertEquals(40, result.get(0).type().autonomy());
    }

    @Test
    @DisplayName("Filters by optional vehicle type and returns empty immediately when requested type is restricted")
    void filtersByOptionalTypeAndHandlesRestrictedType() {
        Vehicle cargoBike = vehicle(102L, "CB-60", cargoBikeType, VehicleStatus.AVAILABLE, true, false, 60.0, false);
        when(vehicleTypeRepository.existsByIdAndMunicipality_Id(CARGO_TYPE_ID, MUNICIPALITY_ID)).thenReturn(true);
        when(vehicleTypeRepository.existsByIdAndMunicipality_Id(TRICYCLE_TYPE_ID, MUNICIPALITY_ID)).thenReturn(true);
        when(restrictionRepository.findRestrictedVehicleTypeIds(MUNICIPALITY_ID, TEAM_ID))
                .thenReturn(Set.of(TRICYCLE_TYPE_ID));
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, CARGO_TYPE_ID, null, null, 25.0)))
                .thenReturn(List.of(cargoBike));

        List<BookableVehicleResponse> cargoResults = service.browseAvailableVehicles(HUB_ID, CARGO_TYPE_ID, null, null);
        assertEquals(List.of("CB-60"),
                cargoResults.stream().map(BookableVehicleResponse::uniqueSerial).toList());

        List<BookableVehicleResponse> restrictedResults = service.browseAvailableVehicles(HUB_ID, TRICYCLE_TYPE_ID, null, null);
        assertEquals(List.of(), restrictedResults);
        verify(vehicleRepository).findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, CARGO_TYPE_ID, null, null, 25.0));
    }

    @Test
    @DisplayName("Rejects non-field-worker, missing user, or inactive user")
    void rejectsUnauthorizedOrInactiveCallers() {
        doThrow(new ForbiddenOperationException("Forbidden"))
                .when(callerGuard).requireFieldWorkerAccess();
        assertThrows(ForbiddenOperationException.class, () -> service.browseAvailableVehicles(HUB_ID, null, null, null));
        verifyNoInteractions(vehicleRepository);

        doReturn(MUNICIPALITY_ID).when(callerGuard).requireFieldWorkerAccess();
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID)).thenReturn(Optional.empty());
        assertThrows(ForbiddenOperationException.class, () -> service.browseAvailableVehicles(HUB_ID, null, null, null));

        AppUser inactiveWorker = new AppUser(
                municipality, team, "Paulo Inactive", "paulo-inactive", "hash", AppUserRole.FIELD_WORKER);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(Optional.of(inactiveWorker));
        assertThrows(ForbiddenOperationException.class, () -> service.browseAvailableVehicles(HUB_ID, null, null, null));
    }

    @Test
    @DisplayName("Rejects missing hub or invalid typeId")
    void rejectsMissingHubOrInvalidTypeId() {
        when(hubRepository.findByIdAndMunicipality_Id(999L, MUNICIPALITY_ID)).thenReturn(Optional.empty());
        assertThrows(HubNotFoundException.class, () -> service.browseAvailableVehicles(999L, null, null, null));

        when(vehicleTypeRepository.existsByIdAndMunicipality_Id(888L, MUNICIPALITY_ID)).thenReturn(false);
        assertThrows(InvalidVehicleAssignmentException.class, () -> service.browseAvailableVehicles(HUB_ID, 888L, null, null));
        assertThrows(InvalidVehicleAssignmentException.class, () -> service.browseAvailableVehicles(HUB_ID, 0L, null, null));
        assertThrows(InvalidVehicleAssignmentException.class, () -> service.browseAvailableVehicles(HUB_ID, -1L, null, null));
        verifyNoInteractions(vehicleRepository);
    }

    @Test
    @DisplayName("Applies minLoad and minAutonomy together (AND) with boundary and below-limit values")
    void appliesLoadAndAutonomyFiltersTogether() {
        Vehicle validEBike = vehicle(101L, "EB-80", eBikeType, VehicleStatus.AVAILABLE, true, false, 80.0, false);
        Vehicle cargoBike = vehicle(102L, "CB-60", cargoBikeType, VehicleStatus.AVAILABLE, true, false, 60.0, false);
        Vehicle tricycle = vehicle(103L, "TR-40", tricycleType, VehicleStatus.AVAILABLE, true, false, 90.0, false);

        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, 50, 30, 25.0)))
                .thenReturn(List.of(cargoBike));
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, 60, 48, 25.0)))
                .thenReturn(List.of(cargoBike));
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, 61, 48, 25.0)))
                .thenReturn(List.of());
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, 60, 49, 25.0)))
                .thenReturn(List.of());
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, null, 30, 25.0)))
                .thenReturn(List.of(validEBike, cargoBike, tricycle));
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, 50, null, 25.0)))
                .thenReturn(List.of(cargoBike, tricycle));

        assertEquals(List.of("CB-60"),
                service.browseAvailableVehicles(HUB_ID, null, 50, 30).stream()
                        .map(BookableVehicleResponse::uniqueSerial).toList());
        assertEquals(List.of("CB-60"),
                service.browseAvailableVehicles(HUB_ID, null, 60, 48).stream()
                        .map(BookableVehicleResponse::uniqueSerial).toList());
        assertEquals(List.of(), service.browseAvailableVehicles(HUB_ID, null, 61, 48));
        assertEquals(List.of(), service.browseAvailableVehicles(HUB_ID, null, 60, 49));
        assertEquals(List.of("EB-80", "CB-60", "TR-40"),
                service.browseAvailableVehicles(HUB_ID, null, null, 30).stream()
                        .map(BookableVehicleResponse::uniqueSerial).toList());
        assertEquals(List.of("CB-60", "TR-40"),
                service.browseAvailableVehicles(HUB_ID, null, 50, null).stream()
                        .map(BookableVehicleResponse::uniqueSerial).toList());
    }

    @Test
    @DisplayName("Rejects negative minLoad or minAutonomy")
    void rejectsNegativeLoadOrAutonomyFilters() {
        assertThrows(InvalidVehicleAssignmentException.class,
                () -> service.browseAvailableVehicles(HUB_ID, null, -1, null));
        assertThrows(InvalidVehicleAssignmentException.class,
                () -> service.browseAvailableVehicles(HUB_ID, null, null, -1));
        verifyNoInteractions(vehicleRepository);
    }
    private Vehicle vehicle(
            long id,
            String serial,
            VehicleType type,
            VehicleStatus status,
            boolean active,
            boolean deleted,
            Double batteryPercent,
            boolean pendingMaintenance) {
        Vehicle vehicle = new Vehicle(serial, type, hub, status, municipality);
        ReflectionTestUtils.setField(vehicle, "id", id);
        if (!active) {
            vehicle.deactivate();
        }
        if (deleted) {
            vehicle.softDelete();
        }
        vehicle.updateBatteryPercent(batteryPercent);
        vehicle.markPendingMaintenance(pendingMaintenance);
        return vehicle;
    }
}
