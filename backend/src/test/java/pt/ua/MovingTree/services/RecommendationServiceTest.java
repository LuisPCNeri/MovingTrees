package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.domain.VehicleRecommendationEngine;
import pt.ua.MovingTree.dtos.CreateRecommendationRequest;
import pt.ua.MovingTree.dtos.RecommendationResponse;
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
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.BookableVehicleFilter;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Recommendation service unit tests")
class RecommendationServiceTest {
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
    private VehicleRepository vehicleRepository;
    @Mock
    private TeamVehicleTypeRestrictionRepository restrictionRepository;

    private RecommendationService service;
    private Municipality municipality;
    private Team team;
    private AppUser fieldWorker;
    private Hub hub;
    private VehicleType eBikeType;
    private VehicleType cargoBikeType;
    private VehicleType tricycleType;

    @BeforeEach
    void setUp() {
        service = new RecommendationService(
                callerGuard,
                userRepository,
                hubRepository,
                vehicleRepository,
                restrictionRepository,
                new VehicleRecommendationEngine());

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
    @DisplayName("Returns ranked suggestions with maximum load and autonomy for the hub")
    @Requirement("MT-36")
    void returnsRankedSuggestionsWithLoadAndAutonomy() {
        Vehicle cargoBike = vehicle(101L, "MT-CB-01", cargoBikeType, 60.0);
        Vehicle tricycle = vehicle(102L, "TR-80", tricycleType, 90.0);
        Vehicle eBike = vehicle(103L, "EB-15", eBikeType, 80.0);
        stubBookable(cargoBike, tricycle, eBike);

        RecommendationResponse response = service.recommend(request(HUB_ID, 50, 12));

        assertEquals(HUB_ID, response.hubId());
        assertEquals(50, response.requiredLoadKg());
        assertEquals(12, response.requiredDistanceKm());
        assertEquals(List.of("MT-CB-01", "TR-80"),
                response.vehicles().stream().map(RecommendationResponse.Suggestion::uniqueSerial).toList());
        assertEquals(List.of("Cargo Bike", "Tricycle"),
                response.vehicles().stream().map(RecommendationResponse.Suggestion::type).toList());
        assertEquals(60, response.vehicles().get(0).maxLoadKg());
        assertEquals(48, response.vehicles().get(0).autonomyKm());
        assertEquals(60.0, response.vehicles().get(0).batteryPercent());
        assertEquals(List.of(), response.unmet());
        assertNull(response.message());
        verify(vehicleRepository).findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, null, null, 25.0));
    }

    @Test
    @DisplayName("Compares the required distance against the vehicle type autonomy")
    @Requirement("MT-36")
    void comparesRequiredDistanceAgainstAutonomy() {
        Vehicle exactlyOnRange = vehicle(101L, "CB-12", cargoBikeTypeWith(50L, "Cargo Bike 12 km", 60, 12), 80.0);
        Vehicle belowRange = vehicle(102L, "CB-11", cargoBikeTypeWith(51L, "Cargo Bike 11 km", 60, 11), 80.0);
        stubBookable(exactlyOnRange, belowRange);

        RecommendationResponse response = service.recommend(request(HUB_ID, 50, 12));

        assertEquals(List.of("CB-12"),
                response.vehicles().stream().map(RecommendationResponse.Suggestion::uniqueSerial).toList());
        assertEquals(12, response.vehicles().get(0).autonomyKm());
    }

    @Test
    @DisplayName("Returns an explicit no suitable vehicle payload naming the unmet load")
    @Requirement("MT-36")
    void returnsExplicitNoSuitableVehiclePayloadForLoad() {
        stubBookable(
                vehicle(101L, "CB-60", cargoBikeType, 80.0),
                vehicle(102L, "TR-80", tricycleType, 90.0));

        RecommendationResponse response = service.recommend(request(HUB_ID, 120, 12));

        assertEquals(List.of(), response.vehicles());
        assertEquals(List.of("loadKg"), response.unmet());
        assertEquals("No available vehicle can carry 120 kg.", response.message());
    }

    @Test
    @DisplayName("Returns an explicit no suitable vehicle payload naming the unmet distance")
    @Requirement("MT-36")
    void returnsExplicitNoSuitableVehiclePayloadForDistance() {
        stubBookable(
                vehicle(101L, "CB-60", cargoBikeType, 80.0),
                vehicle(102L, "TR-80", tricycleType, 90.0));

        RecommendationResponse response = service.recommend(request(HUB_ID, 50, 60));

        assertEquals(List.of(), response.vehicles());
        assertEquals(List.of("distanceKm"), response.unmet());
        assertEquals("No available vehicle can cover 60 km.", response.message());
    }

    @Test
    @DisplayName("Excludes vehicle types restricted for the caller's team")
    @Requirement("MT-36")
    void excludesVehicleTypesRestrictedForTheTeam() {
        when(restrictionRepository.findRestrictedVehicleTypeIds(MUNICIPALITY_ID, TEAM_ID))
                .thenReturn(Set.of(TRICYCLE_TYPE_ID));
        stubBookable(
                vehicle(101L, "MT-CB-01", cargoBikeType, 60.0),
                vehicle(102L, "TR-80", tricycleType, 90.0));

        RecommendationResponse response = service.recommend(request(HUB_ID, 50, 12));

        assertEquals(List.of("MT-CB-01"),
                response.vehicles().stream().map(RecommendationResponse.Suggestion::uniqueSerial).toList());
    }

    @Test
    @DisplayName("Rejects a hub outside the caller's municipality")
    @Requirement("MT-36")
    void rejectsMissingHub() {
        when(hubRepository.findByIdAndMunicipality_Id(999L, MUNICIPALITY_ID)).thenReturn(Optional.empty());

        assertThrows(HubNotFoundException.class, () -> service.recommend(request(999L, 50, 12)));
        verifyNoInteractions(vehicleRepository);
    }

    @Test
    @DisplayName("Rejects an unknown or inactive caller")
    @Requirement("MT-36")
    void rejectsUnauthorizedOrInactiveCallers() {
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID)).thenReturn(Optional.empty());
        assertThrows(ForbiddenOperationException.class, () -> service.recommend(request(HUB_ID, 50, 12)));

        AppUser inactiveWorker = new AppUser(
                municipality, team, "Inactive", "inactive", "hash", AppUserRole.FIELD_WORKER);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(Optional.of(inactiveWorker));
        assertThrows(ForbiddenOperationException.class, () -> service.recommend(request(HUB_ID, 50, 12)));

        AppUser operator = new AppUser(
                municipality, team, "Operator", "operator", "hash", AppUserRole.FLEET_OPERATOR);
        operator.changeStatus(AppUserStatus.ACTIVE);
        when(userRepository.findByMunicipality_IdAndId(MUNICIPALITY_ID, USER_ID))
                .thenReturn(Optional.of(operator));
        assertThrows(ForbiddenOperationException.class, () -> service.recommend(request(HUB_ID, 50, 12)));

        verifyNoInteractions(vehicleRepository);
    }

    @Test
    @DisplayName("Stops before reading data when the caller is forbidden")
    @Requirement("MT-36")
    void stopsWhenCallerIsForbidden() {
        when(callerGuard.requireFieldWorkerAccess())
                .thenThrow(new ForbiddenOperationException("Only field workers can access vehicle availability"));

        assertThrows(ForbiddenOperationException.class, () -> service.recommend(request(HUB_ID, 50, 12)));
        verifyNoInteractions(userRepository, hubRepository, vehicleRepository, restrictionRepository);
    }

    private void stubBookable(Vehicle... vehicles) {
        when(vehicleRepository.findBookable(
                new BookableVehicleFilter(MUNICIPALITY_ID, HUB_ID, null, null, null, 25.0)))
                .thenReturn(List.of(vehicles));
    }

    private static CreateRecommendationRequest request(long hubId, int loadKg, int distanceKm) {
        return new CreateRecommendationRequest(hubId, loadKg, distanceKm);
    }

    private VehicleType cargoBikeTypeWith(long id, String name, int maxLoad, int autonomy) {
        VehicleType type = new VehicleType(name, 750, maxLoad, autonomy, municipality);
        ReflectionTestUtils.setField(type, "id", id);
        return type;
    }

    private Vehicle vehicle(long id, String serial, VehicleType type, Double batteryPercent) {
        Vehicle vehicle = new Vehicle(serial, type, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", id);
        vehicle.updateBatteryPercent(batteryPercent);
        return vehicle;
    }
}
