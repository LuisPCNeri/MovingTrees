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
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class VehicleTypeServiceTest {
    @Mock
    private VehicleTypeRepository vehicleTypeRepository;
    @Mock
    private MunicipalityRepository municipalityRepository;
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
}
