package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.CreateVehicleRequest;
import pt.ua.MovingTree.dtos.VehicleResponse;
import pt.ua.MovingTree.dtos.UpdateVehicleRequest;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.dtos.TransferVehicleRequest;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.VehicleActivationBlockedException;
import pt.ua.MovingTree.exceptions.VehicleInUseException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.SameHubTransferException;
import pt.ua.MovingTree.exceptions.DuplicateVehicleSerialException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Vehicle service tests")
class VehicleServiceTest {
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private CallerGuard callerGuard;
    @Mock
    private VehicleLifecycleService vehicleLifecycleService;
    @Mock
    private VehicleActivationBlockerChecker activationBlockerChecker;
    @Mock
    private HubOccupancyMonitor hubOccupancyMonitor;
    @Mock
    private AvailabilityRecomputationService availabilityService;
    @Mock
    private Clock clock;
    @InjectMocks
    private VehicleService service;

    @BeforeEach
    void setUp() {
        lenient().when(clock.instant()).thenReturn(Instant.parse("2030-01-01T10:00:00Z"));
    }

    @Test
    @DisplayName("Registers a vehicle as available in the caller's municipality")
    @Requirement("MT-31")
    void registersVehicleAsAvailableInCallersMunicipality() {
        Municipality municipality = municipality(42L, "Operator municipality");
        VehicleType vehicleType = new VehicleType("Scooter", 500, 120, 80, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 1L);
        Hub hub = new Hub(municipality, "Central", 0, 0);
        ReflectionTestUtils.setField(hub, "id", 5L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.of(vehicleType));
        when(hubRepository.findByIdAndMunicipality_Id(5L, 42L)).thenReturn(Optional.of(hub));
        when(vehicleRepository.save(any(Vehicle.class))).thenAnswer(invocation -> {
            Vehicle vehicle = invocation.getArgument(0);
            ReflectionTestUtils.setField(vehicle, "id", 9L);
            return vehicle;
        });

        VehicleResponse response = service.register(new CreateVehicleRequest("VH-001", 1L, 5L));

        assertEquals(9L, response.id());
        assertEquals(VehicleStatus.AVAILABLE, response.status());
        assertEquals(42L, response.municipality().id());
        verify(vehicleRepository).save(any(Vehicle.class));
        verify(vehicleLifecycleService).recordInitialStatus(any(Vehicle.class), eq("Vehicle registered"));
        verify(hubOccupancyMonitor).recalculate(hub);
    }

    @Test
    @DisplayName("Rejects a hub from another municipality")
    void rejectsHubFromAnotherMunicipality() {
        Municipality operatorMunicipality = municipality(42L, "Operator municipality");
        VehicleType vehicleType = new VehicleType("Scooter", 500, 120, 80, operatorMunicipality);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.of(vehicleType));
        when(hubRepository.findByIdAndMunicipality_Id(5L, 42L)).thenReturn(Optional.empty());

        InvalidVehicleAssignmentException exception = assertThrows(
                InvalidVehicleAssignmentException.class,
                () -> service.register(new CreateVehicleRequest("VH-001", 1L, 5L)));

        assertEquals("hubId", exception.getField());
        verify(vehicleRepository, never()).save(any(Vehicle.class));
    }

    @Test
    @DisplayName("Rejects a vehicle type from another municipality")
    void rejectsVehicleTypeFromAnotherMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.empty());

        InvalidVehicleAssignmentException exception = assertThrows(
                InvalidVehicleAssignmentException.class,
                () -> service.register(new CreateVehicleRequest("VH-001", 1L, 5L)));

        assertEquals("vehicleTypeId", exception.getField());
        verify(hubRepository, never()).findByIdAndMunicipality_Id(any(), any());
    }

    @Test
    @DisplayName("Applies filter combinations and pagination limits")
    void appliesFilterCombinationsAndPaginationLimits() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.existsByIdAndMunicipality_Id(5L, 42L)).thenReturn(true);
        when(vehicleTypeRepository.existsByIdAndMunicipality_Id(1L, 42L)).thenReturn(true);
        when(vehicleRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        service.list(VehicleStatus.AVAILABLE, 5L, 1L, 0, 20);
        service.list(VehicleStatus.MAINTENANCE, null, null, 2, 100);

        org.mockito.ArgumentCaptor<Pageable> pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(vehicleRepository, org.mockito.Mockito.times(2)).findAll(any(Specification.class), pageable.capture());
        assertEquals(0, pageable.getAllValues().get(0).getPageNumber());
        assertEquals(20, pageable.getAllValues().get(0).getPageSize());
        assertEquals(2, pageable.getAllValues().get(1).getPageNumber());
        assertEquals(100, pageable.getAllValues().get(1).getPageSize());
        assertTrue(pageable.getAllValues().get(0).getSort().isSorted());
    }

    @Test
    @DisplayName("Rejects invalid pagination bounds")
    void rejectsInvalidPaginationBounds() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, -1, 20));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 0));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 101));
    }

    @Test
    @DisplayName("Rejects filters outside the caller's municipality")
    void rejectsFiltersOutsideCallersMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.existsByIdAndMunicipality_Id(5L, 42L)).thenReturn(false);
        assertThrows(InvalidVehicleAssignmentException.class,
                () -> service.list(null, 5L, null, 0, 20));
        verify(vehicleRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    @Test
    @DisplayName("Transfers an idle vehicle and returns its updated hub assignment")
    @Requirement("MT-33")
    void transfersIdleVehicleToTargetHub() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Hub currentHub = new Hub(municipality, "Current", 0, 0);
        ReflectionTestUtils.setField(currentHub, "id", 5L);
        Hub targetHub = new Hub(municipality, "Target", 1, 1);
        ReflectionTestUtils.setField(targetHub, "id", 6L);
        Vehicle vehicle = vehicleForTransfer(municipality, currentHub, VehicleStatus.AVAILABLE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(10L, 42L))
                .thenReturn(Optional.of(vehicle));
        when(hubRepository.findByIdAndMunicipality_Id(6L, 42L)).thenReturn(Optional.of(targetHub));
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.transfer(10L, new TransferVehicleRequest(6L));

        assertEquals(6L, response.hub().id());
        assertEquals(targetHub, vehicle.getHub());
        verify(vehicleRepository).saveAndFlush(vehicle);
        verify(hubOccupancyMonitor).recalculate(targetHub);
        verify(hubOccupancyMonitor).recalculate(currentHub);
    }

    @Test
    @DisplayName("Rejects transfer while the vehicle is in use")
    @Requirement("MT-33")
    void rejectsTransferForVehicleInUse() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = vehicleForTransfer(municipality, null, VehicleStatus.IN_USE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(10L, 42L))
                .thenReturn(Optional.of(vehicle));

        assertThrows(VehicleInUseException.class,
                () -> service.transfer(10L, new TransferVehicleRequest(6L)));
        verify(hubRepository, never()).findByIdAndMunicipality_Id(any(), any());
        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    @DisplayName("Rejects transfer when the target hub does not exist")
    void rejectsTransferForMissingTargetHub() {
        assertTransferTargetNotFound();
    }

    @Test
    @DisplayName("Rejects transfer when the target hub belongs to another municipality")
    void rejectsTransferForForeignTargetHub() {
        assertTransferTargetNotFound();
    }

    @Test
    @DisplayName("Rejects transfer when the vehicle belongs to another municipality")
    void rejectsTransferForForeignVehicle() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(10L, 42L))
                .thenReturn(Optional.empty());

        assertThrows(VehicleNotFoundException.class,
                () -> service.transfer(10L, new TransferVehicleRequest(6L)));
        verify(hubRepository, never()).findByIdAndMunicipality_Id(any(), any());
    }

    @Test
    @DisplayName("Rejects transfer to the vehicle's current hub")
    @Requirement("MT-33")
    void rejectsTransferToCurrentHub() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Hub currentHub = new Hub(municipality, "Current", 0, 0);
        ReflectionTestUtils.setField(currentHub, "id", 5L);
        Vehicle vehicle = vehicleForTransfer(municipality, currentHub, VehicleStatus.AVAILABLE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(10L, 42L))
                .thenReturn(Optional.of(vehicle));
        when(hubRepository.findByIdAndMunicipality_Id(5L, 42L)).thenReturn(Optional.of(currentHub));

        assertThrows(SameHubTransferException.class,
                () -> service.transfer(10L, new TransferVehicleRequest(5L)));
        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @Test
    @DisplayName("Blocks updates for a reserved vehicle")
    @Requirement("MT-32")
    void blocksUpdateForReservedVehicle() {
        assertUpdateBlockedForStatus(VehicleStatus.RESERVED);
    }

    @Test
    @DisplayName("Blocks updates for a vehicle on an active trip")
    @Requirement("MT-32")
    void blocksUpdateForVehicleOnActiveTrip() {
        assertUpdateBlockedForStatus(VehicleStatus.IN_USE);
    }

    @Test
    @DisplayName("Allows a vehicle to keep its own serial")
    @Requirement("MT-31")
    void sameSerialDoesNotConflictWithVehicleItself() {
        Municipality municipality = municipality(42L, "Operator municipality");
        VehicleType vehicleType = new VehicleType("Scooter", 500, 120, 80, municipality);
        Hub hub = new Hub(municipality, "Central", 0, 0);
        Vehicle vehicle = new Vehicle("VH-001", vehicleType, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.existsByUniqueSerialAndIdNot("VH-001", 1L)).thenReturn(false);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.of(vehicleType));
        when(hubRepository.findByIdAndMunicipality_Id(5L, 42L)).thenReturn(Optional.of(hub));
        doAnswer(invocation -> {
            Vehicle updated = invocation.getArgument(0);
            updated.changeStatus(invocation.getArgument(1));
            return null;
        }).when(vehicleLifecycleService).changeStatus(any(Vehicle.class), any(VehicleStatus.class), any());

        VehicleResponse response = service.update(
                1L, new UpdateVehicleRequest("VH-001", 1L, 5L, VehicleStatus.MAINTENANCE));

        assertEquals(VehicleStatus.MAINTENANCE, response.status());
        verify(vehicleRepository).existsByUniqueSerialAndIdNot("VH-001", 1L);
        verify(vehicleLifecycleService).changeStatus(vehicle, VehicleStatus.MAINTENANCE, "Vehicle updated");
    }

    @Test
    @DisplayName("Recalculates both hubs when an update moves the vehicle")
    @Requirement("MT-34")
    void recalculatesBothHubsWhenUpdateMovesVehicle() {
        Municipality municipality = municipality(42L, "Operator municipality");
        VehicleType vehicleType = new VehicleType("Scooter", 500, 120, 80, municipality);
        Hub sourceHub = new Hub(municipality, "Source", 0, 0);
        ReflectionTestUtils.setField(sourceHub, "id", 5L);
        Hub targetHub = new Hub(municipality, "Target", 1, 1);
        ReflectionTestUtils.setField(targetHub, "id", 6L);
        Vehicle vehicle = new Vehicle("VH-001", vehicleType, sourceHub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.existsByUniqueSerialAndIdNot("VH-001", 1L)).thenReturn(false);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.of(vehicleType));
        when(hubRepository.findByIdAndMunicipality_Id(6L, 42L)).thenReturn(Optional.of(targetHub));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.update(
                1L, new UpdateVehicleRequest("VH-001", 1L, 6L, VehicleStatus.AVAILABLE));

        assertEquals(6L, response.hub().id());
        assertEquals(targetHub, vehicle.getHub());
        verify(vehicleRepository).save(vehicle);
        verify(vehicleRepository).flush();
        verify(hubOccupancyMonitor).recalculate(targetHub);
        verify(hubOccupancyMonitor).recalculate(sourceHub);
    }

    @Test
    @DisplayName("Does not recalculate occupancy when an update keeps the same hub")
    void doesNotRecalculateOccupancyWhenUpdateKeepsTheSameHub() {
        Municipality municipality = municipality(42L, "Operator municipality");
        VehicleType vehicleType = new VehicleType("Scooter", 500, 120, 80, municipality);
        Hub hub = new Hub(municipality, "Central", 0, 0);
        ReflectionTestUtils.setField(hub, "id", 5L);
        Vehicle vehicle = new Vehicle("VH-001", vehicleType, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.existsByUniqueSerialAndIdNot("VH-001", 1L)).thenReturn(false);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.of(vehicleType));
        when(hubRepository.findByIdAndMunicipality_Id(5L, 42L)).thenReturn(Optional.of(hub));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        service.update(1L, new UpdateVehicleRequest("VH-001", 1L, 5L, VehicleStatus.AVAILABLE));

        verify(vehicleRepository, never()).flush();
        verify(hubOccupancyMonitor, never()).recalculate(any());
    }

    @Test
    @DisplayName("Does not record a transition when the status is unchanged")
    @Requirement("MT-32")
    void doesNotRecordTransitionWhenStatusIsUnchanged() {
        Municipality municipality = municipality(42L, "Operator municipality");
        VehicleType vehicleType = new VehicleType("Scooter", 500, 120, 80, municipality);
        Hub hub = new Hub(municipality, "Central", 0, 0);
        Vehicle vehicle = new Vehicle("VH-001", vehicleType, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.existsByUniqueSerialAndIdNot("VH-001", 1L)).thenReturn(false);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(1L, 42L)).thenReturn(Optional.of(vehicleType));
        when(hubRepository.findByIdAndMunicipality_Id(5L, 42L)).thenReturn(Optional.of(hub));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.update(
                1L, new UpdateVehicleRequest("VH-001", 1L, 5L, VehicleStatus.AVAILABLE));

        assertEquals(VehicleStatus.AVAILABLE, response.status());
        verify(vehicleRepository).save(vehicle);
        verify(vehicleLifecycleService, never()).changeStatus(any(Vehicle.class), any(), any());
    }

    @Test
    @DisplayName("Rejects a serial used by another vehicle")
    @Requirement("MT-31")
    void rejectsSerialUsedByAnotherVehicle() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = new Vehicle(
                "VH-001",
                new VehicleType("Scooter", 500, 120, 80, municipality),
                new Hub(municipality, "Central", 0, 0),
                VehicleStatus.AVAILABLE,
                municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.existsByUniqueSerialAndIdNot("VH-002", 1L)).thenReturn(true);

        assertThrows(DuplicateVehicleSerialException.class,
                () -> service.update(1L, new UpdateVehicleRequest("VH-002", 1L, 5L, VehicleStatus.AVAILABLE)));
        verify(vehicleRepository, never()).save(any(Vehicle.class));
        verify(vehicleLifecycleService, never()).changeStatus(any(Vehicle.class), any(), any());
    }

    @Test
    @DisplayName("Blocks deletion for a reserved vehicle")
    @Requirement("MT-31")
    void blocksDeleteForReservedVehicle() {
        assertDeleteBlockedForStatus(VehicleStatus.RESERVED);
    }

    @Test
    @DisplayName("Blocks deletion for a vehicle on an active trip")
    @Requirement("MT-31")
    void blocksDeleteForVehicleOnActiveTrip() {
        assertDeleteBlockedForStatus(VehicleStatus.IN_USE);
    }

    @Test
    @DisplayName("Soft-deletes an idle vehicle and recalculates its hub occupancy")
    @Requirement("MT-31")
    void softDeletesIdleVehicleWithoutRemovingIt() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Hub hub = new Hub(municipality, "Central", 0, 0);
        Vehicle vehicle = new Vehicle(
                "VH-IDLE",
                new VehicleType("Scooter", 500, 120, 80, municipality),
                hub,
                VehicleStatus.AVAILABLE,
                municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.saveAndFlush(vehicle)).thenReturn(vehicle);

        service.delete(1L);

        assertEquals(true, vehicle.isDeleted());
        verify(vehicleRepository).saveAndFlush(vehicle);
        verify(hubOccupancyMonitor).recalculate(hub);
    }

    @Test
    @DisplayName("Blocks transfer when a future reservation exists")
    void blocksTransferWhenFutureReservationExists() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = vehicleForTransfer(municipality, null, VehicleStatus.AVAILABLE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(10L, 42L))
                .thenReturn(Optional.of(vehicle));
        when(reservationRepository.existsCurrentOrFutureForVehicle(
                eq(10L), any(), eq(Instant.parse("2030-01-01T10:00:00Z"))))
                .thenReturn(true);

        assertThrows(VehicleInUseException.class,
                () -> service.transfer(10L, new TransferVehicleRequest(6L)));

        verify(hubRepository, never()).findByIdAndMunicipality_Id(any(), any());
        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    @ParameterizedTest
    @EnumSource(value = VehicleStatus.class, names = {"AVAILABLE", "RESERVED", "MAINTENANCE", "OUT_OF_SERVICE"})
    @DisplayName("Deactivates a vehicle unless it is in use")
    @Requirement("MT-32")
    void deactivatesVehicleUnlessItIsInUse(VehicleStatus status) {
        Vehicle vehicle = vehicle(status);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.changeActivation(1L, false);

        assertFalse(response.active());
        assertFalse(vehicle.isActive());
        assertEquals(status, vehicle.getStatus());
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    @DisplayName("Blocks deactivation while the vehicle is in use")
    @Requirement("MT-32")
    void blocksDeactivationWhileVehicleIsInUse() {
        Vehicle vehicle = vehicle(VehicleStatus.IN_USE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(1L, 42L)).thenReturn(Optional.of(vehicle));

        assertThrows(VehicleInUseException.class, () -> service.changeActivation(1L, false));

        assertTrue(vehicle.isActive());
        verify(vehicleRepository, never()).save(any(Vehicle.class));
    }

    @Test
    @DisplayName("Reactivates a vehicle when no blocker exists")
    @Requirement("MT-32")
    void reactivatesVehicleWhenNoBlockerExists() {
        Vehicle vehicle = vehicle(VehicleStatus.AVAILABLE);
        vehicle.deactivate();
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(activationBlockerChecker.findBlockers(vehicle)).thenReturn(Set.of());
        when(vehicleRepository.save(vehicle)).thenReturn(vehicle);

        VehicleResponse response = service.changeActivation(1L, true);

        assertTrue(response.active());
        assertTrue(vehicle.isActive());
        verify(vehicleRepository).save(vehicle);
    }

    @Test
    @DisplayName("Shows why a vehicle is unavailable")
    @Requirement("MT-45")
    void showsWhyAVehicleIsUnavailable() {
        Vehicle vehicle = vehicle(VehicleStatus.AVAILABLE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(availabilityService.findBlockers(vehicle))
                .thenReturn(Set.of(VehicleActivationBlocker.ACTIVE_FAULT, VehicleActivationBlocker.INSUFFICIENT_BATTERY));

        VehicleResponse response = service.getById(1L);

        assertEquals(
                List.of(VehicleActivationBlocker.INSUFFICIENT_BATTERY, VehicleActivationBlocker.ACTIVE_FAULT),
                response.unavailableReasons());
    }

    @ParameterizedTest
    @EnumSource(VehicleActivationBlocker.class)
    @DisplayName("Blocks reactivation for each outstanding vehicle blocker")
    @Requirement("MT-32")
    void blocksReactivationForEachOutstandingVehicleBlocker(VehicleActivationBlocker blocker) {
        Vehicle vehicle = vehicle(VehicleStatus.AVAILABLE);
        vehicle.deactivate();
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(1L, 42L)).thenReturn(Optional.of(vehicle));
        when(activationBlockerChecker.findBlockers(vehicle)).thenReturn(Set.of(blocker));

        VehicleActivationBlockedException exception = assertThrows(
                VehicleActivationBlockedException.class, () -> service.changeActivation(1L, true));

        assertEquals(Set.of(blocker), exception.getBlockers());
        assertFalse(vehicle.isActive());
        verify(vehicleRepository, never()).save(any(Vehicle.class));
    }

    private static Municipality municipality(long id, String name) {
        Municipality municipality = new Municipality(name);
        ReflectionTestUtils.setField(municipality, "id", id);
        return municipality;
    }

    private static Vehicle vehicle(VehicleStatus status) {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = new Vehicle(
                "VH-ACTIVE",
                new VehicleType("Scooter", 500, 120, 80, municipality),
                new Hub(municipality, "Central", 0, 0),
                status,
                municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        return vehicle;
    }

    private void assertUpdateBlockedForStatus(VehicleStatus status) {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = new Vehicle(
                "VH-ACTIVE",
                new VehicleType("Scooter", 500, 120, 80, municipality),
                new Hub(municipality, "Central", 0, 0),
                status,
                municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));

        assertThrows(VehicleInUseException.class,
                () -> service.update(1L, new UpdateVehicleRequest("VH-ACTIVE", 1L, 5L, VehicleStatus.AVAILABLE)));
        verify(vehicleRepository, never()).save(any(Vehicle.class));
        verify(vehicleLifecycleService, never()).changeStatus(any(Vehicle.class), any(), any());
    }

    private void assertDeleteBlockedForStatus(VehicleStatus status) {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = new Vehicle(
                "VH-ACTIVE",
                new VehicleType("Scooter", 500, 120, 80, municipality),
                new Hub(municipality, "Central", 0, 0),
                status,
                municipality);
        ReflectionTestUtils.setField(vehicle, "id", 1L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(1L, 42L)).thenReturn(Optional.of(vehicle));

        assertThrows(VehicleInUseException.class, () -> service.delete(1L));
        verify(vehicleRepository, never()).save(any(Vehicle.class));
        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
        verify(hubOccupancyMonitor, never()).recalculate(any());
        assertEquals(false, vehicle.isDeleted());
    }

    private void assertTransferTargetNotFound() {
        Municipality municipality = municipality(42L, "Operator municipality");
        Vehicle vehicle = vehicleForTransfer(municipality, null, VehicleStatus.AVAILABLE);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleRepository.findForFleetMutation(10L, 42L))
                .thenReturn(Optional.of(vehicle));
        when(hubRepository.findByIdAndMunicipality_Id(6L, 42L)).thenReturn(Optional.empty());

        assertThrows(HubNotFoundException.class,
                () -> service.transfer(10L, new TransferVehicleRequest(6L)));
        verify(vehicleRepository, never()).saveAndFlush(any(Vehicle.class));
    }

    private Vehicle vehicleForTransfer(Municipality municipality, Hub hub, VehicleStatus status) {
        VehicleType vehicleType = new VehicleType("Transfer type", 500, 120, 80, municipality);
        Vehicle vehicle = new Vehicle("VH-TRANSFER", vehicleType, hub, status, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 10L);
        return vehicle;
    }
}
