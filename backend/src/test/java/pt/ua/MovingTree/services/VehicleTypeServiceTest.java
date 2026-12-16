package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.CreateVehicleTypeRequest;
import pt.ua.MovingTree.dtos.VehicleTypeResponse;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.exceptions.DuplicateVehicleTypeNameException;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.VehicleTypeInUseException;
import pt.ua.MovingTree.exceptions.VehicleTypeNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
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
    private AppUserRepository userRepository;
    @Mock
    private TeamVehicleTypeRestrictionRepository restrictionRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private VehicleTypeService service;

    @Test
    @DisplayName("Creates a vehicle type in the caller's municipality")
    @Requirement("MT-31")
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
    @DisplayName("Rejects creating a vehicle type with a duplicate name")
    @Requirement("MT-31")
    void rejectsDuplicateNameOnCreate() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.existsByName("E-Scooter")).thenReturn(true);

        assertThrows(DuplicateVehicleTypeNameException.class,
                () -> service.create(new CreateVehicleTypeRequest("E-Scooter", 500, 120, 80)));
        verify(vehicleTypeRepository, org.mockito.Mockito.never()).save(any(VehicleType.class));
    }

    @Test
    @DisplayName("Rejects non-operators before accessing repositories")
    void rejectsNonOperatorBeforeAccessingRepositories() {
        when(callerGuard.requireFleetOperator()).thenThrow(new ForbiddenOperationException("Only fleet operators"));

        assertThrows(ForbiddenOperationException.class,
                () -> service.create(new CreateVehicleTypeRequest("E-Scooter", 500, 120, 80)));
        verifyNoInteractions(vehicleTypeRepository, municipalityRepository);
    }

    @Test
    @DisplayName("Updates a vehicle type and returns its new characteristics")
    @Requirement("MT-31")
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
    @DisplayName("Does not update a vehicle type outside the caller's municipality")
    void doesNotUpdateTypeOutsideCallerMunicipality() {
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L)).thenReturn(java.util.Optional.empty());

        assertThrows(VehicleTypeNotFoundException.class,
                () -> service.update(7L, new CreateVehicleTypeRequest("New", 650, 150, 100)));
        verify(vehicleTypeRepository, org.mockito.Mockito.never()).save(any());
    }

    @Test
    @DisplayName("Lists vehicle types for fleet operator in municipality")
    void listsTypesForFleetOperator() {
        when(callerGuard.requireVehicleTypeReader())
                .thenReturn(new CallerGuard.CallerIdentity(42L, pt.ua.MovingTree.enums.AppUserRole.FLEET_OPERATOR, null));
        Municipality municipality = new Municipality("M");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        VehicleType eBike = new VehicleType("E-Bike", 500, 15, 40, municipality);
        ReflectionTestUtils.setField(eBike, "id", 1L);
        when(vehicleTypeRepository.findAllByMunicipality_IdOrderByNameAsc(42L)).thenReturn(java.util.List.of(eBike));

        var result = service.list();

        assertEquals(1, result.size());
        assertEquals("E-Bike", result.get(0).name());
        verifyNoInteractions(userRepository, restrictionRepository);
    }

    @Test
    @DisplayName("Lists every vehicle type for a municipal administrator setting team restrictions")
    void listsAllTypesForMunicipalAdministrator() {
        when(callerGuard.requireVehicleTypeReader())
                .thenReturn(new CallerGuard.CallerIdentity(42L, pt.ua.MovingTree.enums.AppUserRole.MUNICIPAL_ADMINISTRATOR, 3L));
        Municipality municipality = new Municipality("M");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        VehicleType cargo = new VehicleType("Cargo", 700, 60, 50, municipality);
        VehicleType tricycle = new VehicleType("Tricycle", 900, 150, 35, municipality);
        when(vehicleTypeRepository.findAllByMunicipality_IdOrderByNameAsc(42L)).thenReturn(java.util.List.of(cargo, tricycle));

        var result = service.list();

        assertEquals(java.util.List.of("Cargo", "Tricycle"), result.stream().map(VehicleTypeResponse::name).toList());
        verifyNoInteractions(userRepository, restrictionRepository);
    }

    @Test
    @DisplayName("Lists vehicle types for active field worker and removes team-restricted types")
    void listsTypesForFieldWorkerFilteringRestrictedTypes() {
        when(callerGuard.requireVehicleTypeReader())
                .thenReturn(new CallerGuard.CallerIdentity(42L, pt.ua.MovingTree.enums.AppUserRole.FIELD_WORKER, 10L));
        Municipality municipality = new Municipality("M");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        pt.ua.MovingTree.entities.Team team = new pt.ua.MovingTree.entities.Team(municipality, "Team");
        ReflectionTestUtils.setField(team, "id", 20L);
        pt.ua.MovingTree.entities.AppUser user = new pt.ua.MovingTree.entities.AppUser(
                municipality, team, "Paulo", "paulo", "hash", pt.ua.MovingTree.enums.AppUserRole.FIELD_WORKER);
        user.changeStatus(pt.ua.MovingTree.enums.AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "id", 10L);
        VehicleType eBike = new VehicleType("E-Bike", 500, 15, 40, municipality);
        ReflectionTestUtils.setField(eBike, "id", 1L);
        VehicleType cargo = new VehicleType("Cargo", 700, 60, 50, municipality);
        ReflectionTestUtils.setField(cargo, "id", 2L);
        when(userRepository.findByMunicipality_IdAndId(42L, 10L)).thenReturn(java.util.Optional.of(user));
        when(vehicleTypeRepository.findAllByMunicipality_IdOrderByNameAsc(42L)).thenReturn(java.util.List.of(cargo, eBike));
        when(restrictionRepository.findRestrictedVehicleTypeIds(42L, 20L)).thenReturn(java.util.Set.of(2L));

        var result = service.list();

        assertEquals(1, result.size());
        assertEquals("E-Bike", result.get(0).name());
    }

    @Test
    @DisplayName("Rejects field worker listing when caller user is missing, inactive or wrong role")
    void rejectsInvalidFieldWorkerOnList() {
        when(callerGuard.requireVehicleTypeReader())
                .thenReturn(new CallerGuard.CallerIdentity(42L, pt.ua.MovingTree.enums.AppUserRole.FIELD_WORKER, 10L));
        Municipality municipality = new Municipality("M");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        pt.ua.MovingTree.entities.Team team = new pt.ua.MovingTree.entities.Team(municipality, "Team");
        ReflectionTestUtils.setField(team, "id", 20L);
        when(vehicleTypeRepository.findAllByMunicipality_IdOrderByNameAsc(42L)).thenReturn(java.util.List.of());
        when(userRepository.findByMunicipality_IdAndId(42L, 10L)).thenReturn(java.util.Optional.empty());
        assertThrows(ForbiddenOperationException.class, () -> service.list());

        pt.ua.MovingTree.entities.AppUser inactive = new pt.ua.MovingTree.entities.AppUser(
                municipality, team, "Paulo", "paulo2", "hash", pt.ua.MovingTree.enums.AppUserRole.FIELD_WORKER);
        when(userRepository.findByMunicipality_IdAndId(42L, 10L)).thenReturn(java.util.Optional.of(inactive));
        assertThrows(ForbiddenOperationException.class, () -> service.list());

        pt.ua.MovingTree.entities.AppUser wrongRole = new pt.ua.MovingTree.entities.AppUser(
                municipality, team, "Op", "op", "hash", pt.ua.MovingTree.enums.AppUserRole.FLEET_OPERATOR);
        wrongRole.changeStatus(pt.ua.MovingTree.enums.AppUserStatus.ACTIVE);
        when(userRepository.findByMunicipality_IdAndId(42L, 10L)).thenReturn(java.util.Optional.of(wrongRole));
        assertThrows(ForbiddenOperationException.class, () -> service.list());
    }

    @Test
    @DisplayName("Rejects unauthorized caller on vehicle type list")
    void rejectsUnauthorizedCallerOnList() {
        when(callerGuard.requireVehicleTypeReader())
                .thenThrow(new ForbiddenOperationException("Forbidden"));
        assertThrows(ForbiddenOperationException.class, () -> service.list());
        verifyNoInteractions(vehicleTypeRepository);
    }

    @Test
    @DisplayName("Rejects renaming a vehicle type to an existing name")
    @Requirement("MT-31")
    void rejectsDuplicateNameOnUpdate() {
        Municipality municipality = new Municipality("Operator municipality");
        VehicleType vehicleType = new VehicleType("Old", 400, 100, 60, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 7L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L))
                .thenReturn(java.util.Optional.of(vehicleType));
        when(vehicleTypeRepository.existsByNameAndIdNot("Taken", 7L)).thenReturn(true);

        assertThrows(DuplicateVehicleTypeNameException.class,
                () -> service.update(7L, new CreateVehicleTypeRequest("Taken", 650, 150, 100)));
        verify(vehicleTypeRepository, org.mockito.Mockito.never()).save(any(VehicleType.class));
    }

    @Test
    @DisplayName("Allows a vehicle type to keep its own name on update")
    @Requirement("MT-31")
    void allowsKeepingOwnNameOnUpdate() {
        Municipality municipality = new Municipality("Operator municipality");
        VehicleType vehicleType = new VehicleType("Same", 400, 100, 60, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 7L);
        when(callerGuard.requireFleetOperator()).thenReturn(42L);
        when(vehicleTypeRepository.findByIdAndMunicipality_Id(7L, 42L))
                .thenReturn(java.util.Optional.of(vehicleType));
        when(vehicleTypeRepository.existsByNameAndIdNot("Same", 7L)).thenReturn(false);
        when(vehicleTypeRepository.save(vehicleType)).thenReturn(vehicleType);

        VehicleTypeResponse response = service.update(7L, new CreateVehicleTypeRequest("Same", 650, 150, 100));

        assertEquals("Same", response.name());
        verify(vehicleTypeRepository).save(vehicleType);
    }

    @Test
    @DisplayName("Blocks deleting a vehicle type referenced by vehicles")
    @Requirement("MT-31")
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
    @DisplayName("Deletes an unused vehicle type")
    @Requirement("MT-31")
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
