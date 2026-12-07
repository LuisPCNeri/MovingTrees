package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.domain.ReservationValidator;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.dtos.StartImmediateReservationRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Reservation service tests")
class ReservationServiceTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private AppUserRepository userRepository;
    @Mock
    private TeamVehicleTypeRestrictionRepository restrictionRepository;
    @Mock
    private CallerGuard callerGuard;
    @Mock
    private ReservationLifecycleScheduler lifecycleScheduler;
    @Mock
    private VehicleLifecycleService vehicleLifecycleService;
    @Mock
    private EntityManager entityManager;

    private BatteryTelemetryStore batteryTelemetryStore;
    private ReservationService service;

    @BeforeEach
    void setUp() {
        batteryTelemetryStore = new BatteryTelemetryStore();
        service = new ReservationService(
                reservationRepository,
                vehicleRepository,
                userRepository,
                restrictionRepository,
                callerGuard,
                new ReservationValidator(),
                lifecycleScheduler,
                vehicleLifecycleService,
                entityManager,
                batteryTelemetryStore,
                FIXED_CLOCK);
    }

    @Test
    @DisplayName("Starts an immediate use from the injected Clock and marks the vehicle reserved")
    void startsImmediateUseFromInjectedClockAndReservesVehicle() {
        Fixture fixture = stubValidImmediateFixture(80.0);
        when(reservationRepository.existsOverlapping(
                eq(10L), eq(NOW), eq(NOW.plus(Duration.ofMinutes(45))), any()))
                .thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 99L);
            ReflectionTestUtils.setField(saved, "createdAt", NOW);
            return saved;
        });
        doAnswer(invocation -> {
            Vehicle updated = invocation.getArgument(0);
            updated.changeStatus(invocation.getArgument(1));
            return null;
        }).when(vehicleLifecycleService).changeStatus(any(Vehicle.class), any(VehicleStatus.class), any());

        ReservationResponse response = service.startImmediate(new StartImmediateReservationRequest(10L, 45));

        assertEquals(99L, response.id());
        assertEquals(ReservationStatus.CONFIRMED, response.status());
        assertEquals(10L, response.vehicleId());
        assertEquals(NOW, response.startAt());
        assertEquals(NOW.plus(Duration.ofMinutes(45)), response.endAt());
        assertEquals(NOW.plus(Duration.ofMinutes(15)), response.pickupDeadline());
        assertEquals(VehicleStatus.RESERVED, fixture.vehicle().getStatus());
        verify(vehicleLifecycleService)
                .changeStatus(fixture.vehicle(), VehicleStatus.RESERVED, "Immediate use started");
        verify(lifecycleScheduler, never()).synchronize(any());
    }

    @Test
    @DisplayName("Rejects immediate use when duration exceeds the municipal maximum")
    void rejectsImmediateUseExceedingMaxDuration() {
        stubValidImmediateFixture(80.0);

        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 121)));

        assertEquals("Maximum duration", exception.getRule());
        verify(reservationRepository, never()).saveAndFlush(any());
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Rejects immediate use when an overlapping reservation already exists")
    void rejectsImmediateUseOnOverlap() {
        stubValidImmediateFixture(80.0);
        when(reservationRepository.existsOverlapping(
                eq(10L), eq(NOW), eq(NOW.plus(Duration.ofMinutes(30))), any()))
                .thenReturn(true);

        assertThrows(
                ReservationConflictException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 30)));

        verify(reservationRepository, never()).saveAndFlush(any());
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Rejects non-positive immediate duration")
    void rejectsNonPositiveImmediateDuration() {
        assertThrows(
                InvalidReservationPeriodException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 0)));

        verify(vehicleRepository, never()).findForReservation(any(), any());
    }

    private Fixture stubValidImmediateFixture(double batteryLevel) {
        Municipality municipality = new Municipality("Aveiro");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        Team team = new Team(municipality, "North");
        ReflectionTestUtils.setField(team, "id", 2L);
        VehicleType vehicleType = new VehicleType("Cargo Bike", 500, 100, 50, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 3L);
        Hub hub = new Hub(municipality, "Central Hub", 40.6, -8.6);
        ReflectionTestUtils.setField(hub, "id", 4L);
        Vehicle vehicle = new Vehicle("MT-CB-01", vehicleType, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 10L);
        AppUser user = new AppUser(municipality, team, "Paulo", "paulo", "hash", AppUserRole.FIELD_WORKER);
        user.changeStatus(AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "id", 5L);

        batteryTelemetryStore.update("Aveiro", "MT-CB-01", batteryLevel, NOW);
        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(5L);
        when(userRepository.findByMunicipality_IdAndId(1L, 5L)).thenReturn(Optional.of(user));
        when(vehicleRepository.findForReservation(10L, 1L)).thenReturn(Optional.of(vehicle));
        when(restrictionRepository.isRestricted(1L, 2L, 3L)).thenReturn(false);

        return new Fixture(vehicle);
    }

    private record Fixture(Vehicle vehicle) {
    }
}
