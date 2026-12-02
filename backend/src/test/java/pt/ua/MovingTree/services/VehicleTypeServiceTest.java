package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.CreateVehicleTypeRequest;
import pt.ua.MovingTree.dtos.VehicleTypeResponse;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.VehicleTypeInUseException;
import pt.ua.MovingTree.exceptions.VehicleTypeNotFoundException;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class VehicleTypeServiceTest {
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private MunicipalityRepository municipalityRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private VehicleTypeService service;

    @Test
    void createsTypeInCallersMunicipality() {
        Municipality municipality = new Municipality("Operator municipality");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(municipalityRepository.getReferenceById(42L)).thenReturn(municipality);
        when(vehicleTypeRepository.save(any(VehicleType.class))).thenAnswer(invocation -> {
            VehicleType value = invocation.getArgument(0);
            ReflectionTestUtils.setField(value, "id", 7L);
            return value;
        });

        VehicleTypeResponse response = service.create(new CreateVehicleTypeRequest("E-Scooter", 500, 120, 80));

        assertEquals(7L, response.id());
        assertEquals(42L, response.municipalityId());
        verify(vehicleTypeRepository).save(any(VehicleType.class));
    }

    @Test
    void rejectsNonOperatorBeforeAccessingRepositories() {
        when(callerGuard.requireFleetOperator()).thenThrow(new ForbiddenOperationException("Only fleet operators"));

        assertThrows(ForbiddenOperationException.class,
                () -> service.create(new CreateVehicleTypeRequest("E-Scooter", 500, 120, 80)));
        verifyNoInteractions(vehicleTypeRepository, municipalityRepository);
    }

    @Test
    void updatesTypeAndReturnsItsNewCharacteristics() {
        Municipality municipality = new Municipality("Operator municipality");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        VehicleType vehicleType = new VehicleType("Old", 400, 100, 60, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 7L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L))
                .thenReturn(java.util.Optional.of(vehicleType));
        when(vehicleTypeRepository.save(vehicleType)).thenReturn(vehicleType);

        VehicleTypeResponse response = service.update(7L, new CreateVehicleTypeRequest("New", 650, 150, 100));

        assertEquals("New", response.name());
        assertEquals(650, response.batteryCapacity());
        assertEquals(150, response.maxLoad());
        assertEquals(100, response.autonomy());
        verify(vehicleTypeRepository).save(vehicleType);
    }

    @Test
    void doesNotUpdateTypeOutsideCallerMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L)).thenReturn(java.util.Optional.empty());

        assertThrows(VehicleTypeNotFoundException.class,
                () -> service.update(7L, new CreateVehicleTypeRequest("New", 650, 150, 100)));
        verify(vehicleTypeRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    void blocksDeletingTypeWhenVehiclesReferenceIt() {
        Municipality municipality = new Municipality("Operator municipality");
        VehicleType vehicleType = new VehicleType("Used", 400, 100, 60, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 7L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L))
                .thenReturn(java.util.Optional.of(vehicleType));
        when(vehicleRepository.existsByVehicleType_Id(7L)).thenReturn(true);

        assertThrows(VehicleTypeInUseException.class, () -> service.delete(7L));
        verify(vehicleTypeRepository, org.mockito.Mockito.never()).delete(any(VehicleType.class));
    }

    @Test
    void deletesUnusedType() {
        Municipality municipality = new Municipality("Operator municipality");
        VehicleType vehicleType = new VehicleType("Unused", 400, 100, 60, municipality);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L))
                .thenReturn(java.util.Optional.of(vehicleType));
        when(vehicleRepository.existsByVehicleType_Id(7L)).thenReturn(false);

        service.delete(7L);

        verify(vehicleTypeRepository).delete(vehicleType);
    }
}
