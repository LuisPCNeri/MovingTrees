package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.CreateVehicleRequest;
import pt.ua.MovingTree.dtos.VehicleResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class VehicleServiceTest {
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private VehicleService service;

    @Test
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
    }

    @Test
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
    void rejectsInvalidPaginationBounds() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, -1, 20));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 0));
        assertThrows(InvalidPagingException.class, () -> service.list(null, null, null, 0, 101));
    }

    @Test
    void rejectsFiltersOutsideCallersMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(hubRepository.existsByIdAndMunicipality_Id(5L, 42L)).thenReturn(false);
        assertThrows(InvalidVehicleAssignmentException.class,
                () -> service.list(null, 5L, null, 0, 20));
        verify(vehicleRepository, never()).findAll(any(Specification.class), any(Pageable.class));
    }

    private static Municipality municipality(long id, String name) {
        Municipality municipality = new Municipality(name);
        ReflectionTestUtils.setField(municipality, "id", id);
        return municipality;
    }
}
