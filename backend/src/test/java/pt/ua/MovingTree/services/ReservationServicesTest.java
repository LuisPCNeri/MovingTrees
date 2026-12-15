package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.domain.ReservationValidator;
import pt.ua.MovingTree.dtos.CreateReservationRequest;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.dtos.StartImmediateReservationRequest;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Team;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ReservationConflictException;
import pt.ua.MovingTree.exceptions.ReservationNotCancellableException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.exceptions.ReservationRuleViolationException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceTicketRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Reservation service tests")
class ReservationServicesTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final Instant DEFAULT_FROM = Instant.EPOCH;
    private static final Instant DEFAULT_TO = Instant.parse("9999-12-31T23:59:59Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private AppUserRepository userRepository;
    @Mock
    private MaintenanceTicketRepository maintenanceTicketRepository;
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
    @Mock
    private ReservationStatusHistoryService statusHistoryService;
    @Mock
    private TripPaymentProcessor paymentProcessor;
    @Mock
    private MunicipalRulesService municipalRulesService;

    private BatteryTelemetryStore batteryTelemetryStore;
    private ReservationCreationService service;
    private ReservationCancellationService cancellationService;
    private ReservationQueryService queryService;
    private MunicipalRuleVersion ruleVersion;

    @BeforeEach
    void setUp() {
        batteryTelemetryStore = new BatteryTelemetryStore();
        Municipality municipality = new Municipality("reservation-rules-test");
        ruleVersion = new MunicipalRuleVersion(
                municipality, 1, NOW, 120, 25, 15, null, null,
                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, 90);
        ReflectionTestUtils.setField(ruleVersion, "id", 100L);
        lenient().when(municipalRulesService.current(any(), any())).thenReturn(ruleVersion);
        lenient().when(municipalRulesService.restrictions(ruleVersion)).thenReturn(List.of());
        service = new ReservationCreationService(
                reservationRepository,
                vehicleRepository,
                userRepository,
                maintenanceTicketRepository,
                restrictionRepository,
                callerGuard,
                new ReservationValidator(),
                lifecycleScheduler,
                vehicleLifecycleService,
                entityManager,
                batteryTelemetryStore,
                statusHistoryService,
                paymentProcessor,
                municipalRulesService,
                FIXED_CLOCK);
        cancellationService = new ReservationCancellationService(
                reservationRepository,
                callerGuard,
                statusHistoryService,
                paymentProcessor,
                vehicleLifecycleService,
                FIXED_CLOCK);
        queryService = new ReservationQueryService(reservationRepository, callerGuard);
    }

    @Test
    @DisplayName("Starts an immediate use from the injected Clock and marks the vehicle reserved")
    @Requirement("MT-37")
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
        verify(statusHistoryService).record(any(Reservation.class), eq(ReservationStatus.CONFIRMED));
        verify(paymentProcessor).holdDeposit(any(Reservation.class));
        verify(vehicleLifecycleService)
                .changeStatus(fixture.vehicle(), VehicleStatus.RESERVED, "Immediate use started");
        verify(lifecycleScheduler, never()).synchronize(any());
    }

    @Test
    @DisplayName("Rejects immediate use when duration exceeds the municipal maximum")
    @Requirement("MT-37")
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
    @Requirement("MT-37")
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
    @DisplayName("Rejects a reservation while a maintenance ticket is not closed")
    void rejectsOpenMaintenanceTicket() {
        stubValidImmediateFixture(80.0);
        when(maintenanceTicketRepository.existsByVehicle_IdAndStatusNot(
                10L, MaintenanceTicketStatus.CLOSED)).thenReturn(true);

        ReservationRuleViolationException exception = assertThrows(
                ReservationRuleViolationException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 30)));

        assertEquals("Maintenance", exception.getRule());
        assertEquals(
                "Maintenance rule violated: vehicle has an open maintenance ticket",
                exception.getMessage());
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

    @Test
    @DisplayName("Uses the persisted battery reading when the in-memory cache is empty")
    void usesPersistedBatteryReadingWhenCacheIsEmpty() {
        stubValidImmediateFixture(80.0, false);
        when(reservationRepository.existsOverlapping(any(), any(), any(), any())).thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        service.startImmediate(new StartImmediateReservationRequest(10L, 30));

        verify(reservationRepository).saveAndFlush(any(Reservation.class));
    }

    @Test
    @DisplayName("Synchronizes stale reserved status before starting an immediate use")
    void synchronizesStaleReservedVehicleBeforeImmediateUse() {
        Fixture fixture = stubValidImmediateFixture(80.0);
        fixture.vehicle().changeStatus(VehicleStatus.RESERVED);
        doAnswer(invocation -> {
            fixture.vehicle().changeStatus(VehicleStatus.AVAILABLE);
            return null;
        }).when(lifecycleScheduler).synchronize(NOW);
        when(reservationRepository.existsOverlapping(
                eq(10L), eq(NOW), eq(NOW.plus(Duration.ofMinutes(30))), any()))
                .thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 101L);
            ReflectionTestUtils.setField(saved, "createdAt", NOW);
            return saved;
        });
        doAnswer(invocation -> {
            Vehicle updated = invocation.getArgument(0);
            updated.changeStatus(invocation.getArgument(1));
            return null;
        }).when(vehicleLifecycleService).changeStatus(any(Vehicle.class), any(VehicleStatus.class), any());

        ReservationResponse response = service.startImmediate(new StartImmediateReservationRequest(10L, 30));

        assertEquals(101L, response.id());
        assertEquals(VehicleStatus.RESERVED, fixture.vehicle().getStatus());
        verify(lifecycleScheduler).synchronize(NOW);
        verify(vehicleLifecycleService)
                .changeStatus(fixture.vehicle(), VehicleStatus.RESERVED, "Immediate use started");
    }

    @Test
    @DisplayName("Translates database exclusion constraint violations into reservation conflicts")
    void translatesConstraintViolationToConflict() {
        stubValidImmediateFixture(80.0);
        when(reservationRepository.existsOverlapping(
                eq(10L), eq(NOW), eq(NOW.plus(Duration.ofMinutes(30))), any()))
                .thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class)))
                .thenThrow(new DataIntegrityViolationException("ex_reservation_vehicle_period"));

        assertThrows(
                ReservationConflictException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 30)));

        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Rejects inactive field workers before loading the vehicle")
    void rejectsInactiveFieldWorker() {
        Municipality municipality = new Municipality("Aveiro");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        Team team = new Team(municipality, "North");
        ReflectionTestUtils.setField(team, "id", 2L);
        AppUser inactive = new AppUser(municipality, team, "Paulo", "paulo", "hash", AppUserRole.FIELD_WORKER);
        ReflectionTestUtils.setField(inactive, "id", 5L);

        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(5L);
        when(userRepository.findByMunicipality_IdAndId(1L, 5L)).thenReturn(Optional.of(inactive));

        assertThrows(
                ForbiddenOperationException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 30)));

        verify(vehicleRepository, never()).findForReservation(any(), any());
    }

    @Test
    @DisplayName("Rejects missing or foreign-municipality vehicle")
    void rejectsMissingVehicle() {
        Municipality municipality = new Municipality("Aveiro");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        Team team = new Team(municipality, "North");
        ReflectionTestUtils.setField(team, "id", 2L);
        AppUser user = new AppUser(municipality, team, "Paulo", "paulo", "hash", AppUserRole.FIELD_WORKER);
        user.changeStatus(AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "id", 5L);

        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(5L);
        when(userRepository.findByMunicipality_IdAndId(1L, 5L)).thenReturn(Optional.of(user));
        when(vehicleRepository.findForReservation(10L, 1L)).thenReturn(Optional.empty());

        assertThrows(
                VehicleNotFoundException.class,
                () -> service.startImmediate(new StartImmediateReservationRequest(10L, 30)));
    }

    @Test
    @DisplayName("Creates a scheduled reservation and synchronizes the scheduler using injected Clock")
    @Requirement("MT-37")
    void createsScheduledReservationUsingInjectedClock() {
        Fixture fixture = stubValidImmediateFixture(80.0);
        Instant start = NOW.plus(Duration.ofMinutes(30));
        Instant end = NOW.plus(Duration.ofMinutes(90));
        when(reservationRepository.existsOverlapping(eq(10L), eq(start), eq(end), any()))
                .thenReturn(false);
        when(reservationRepository.saveAndFlush(any(Reservation.class))).thenAnswer(invocation -> {
            Reservation saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 77L);
            ReflectionTestUtils.setField(saved, "createdAt", NOW);
            return saved;
        });

        ReservationResponse response = service.create(new CreateReservationRequest(10L, start, end));

        assertEquals(77L, response.id());
        assertEquals(ReservationStatus.CONFIRMED, response.status());
        assertEquals(start, response.startAt());
        assertEquals(end, response.endAt());
        assertEquals(VehicleStatus.AVAILABLE, fixture.vehicle().getStatus());
        verify(lifecycleScheduler).synchronize(NOW);
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Maps reservation details for the reservation owner")
    void mapsReservationDetailsForOwner() {
        Reservation reservation = reservationEntity(42L, 5L, true);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FIELD_WORKER, 5L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.of(reservation));

        ReservationResponse response = queryService.getById(42L);

        assertEquals(42L, response.id());
        assertEquals(ReservationStatus.CONFIRMED, response.status());
        assertEquals(10L, response.vehicleId());
        assertEquals(5L, response.userId());
        assertEquals(2L, response.teamId());
        assertEquals("Cargo Bike", response.vehicleName());
        assertEquals("MT-CB-01", response.vehicleCode());
        assertEquals("Central Hub", response.hubName());
        assertEquals(NOW.plus(Duration.ofMinutes(30)), response.startAt());
        assertEquals(NOW.plus(Duration.ofMinutes(90)), response.endAt());
        assertEquals(NOW.plus(Duration.ofMinutes(45)), response.pickupDeadline());
        assertEquals(120, response.maxDurationMinutesSnapshot());
        assertEquals(25, response.minBatteryPercentSnapshot());
        assertEquals(15, response.pickupWindowMinutesSnapshot());
        assertEquals(NOW, response.createdAt());
    }

    @Test
    @DisplayName("Allows fleet operators to view any municipality reservation even without a hub")
    void mapsReservationDetailsForFleetOperatorWithNullHub() {
        Reservation reservation = reservationEntity(42L, 5L, false);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FLEET_OPERATOR, 99L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.of(reservation));

        ReservationResponse response = queryService.getById(42L);

        assertEquals(42L, response.id());
        assertNull(response.hubName());
    }

    @Test
    @DisplayName("Refuses another field worker viewing someone else's reservation")
    void rejectsAnotherFieldWorkersReservation() {
        Reservation reservation = reservationEntity(42L, 5L, true);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FIELD_WORKER, 99L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.of(reservation));

        assertThrows(ForbiddenOperationException.class, () -> queryService.getById(42L));
    }

    @Test
    @DisplayName("Propagates forbidden access when caller is not an authorized reservation viewer")
    void rejectsUnauthorizedReservationViewer() {
        when(callerGuard.requireReservationViewer())
                .thenThrow(new ForbiddenOperationException("Only reservation owners or fleet operators can view reservations"));

        assertThrows(ForbiddenOperationException.class, () -> queryService.getById(42L));

        verifyNoInteractions(reservationRepository);
    }

    @Test
    @DisplayName("Throws ReservationNotFoundException when reservation is missing or in another municipality")
    void rejectsMissingOrForeignReservation() {
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FLEET_OPERATOR, 99L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.empty());

        assertThrows(ReservationNotFoundException.class, () -> queryService.getById(42L));
    }

    @Test
    @DisplayName("Rejects scheduled reservation when startAt is in the past")
    @Requirement("MT-37")
    void rejectsScheduledReservationInThePast() {
        Instant pastStart = NOW.minus(Duration.ofMinutes(1));

        assertThrows(
                InvalidReservationPeriodException.class,
                () -> service.create(new CreateReservationRequest(10L, pastStart, NOW.plus(Duration.ofMinutes(30)))));

        verifyNoInteractions(vehicleRepository, reservationRepository);
    }

    @Test
    @DisplayName("Lists field worker reservations with status and period filters")
    void listsFieldWorkerReservationsWithStatusAndPeriodFilters() {
        Reservation reservation = reservationEntity(42L, 5L, true);
        Instant from = NOW;
        Instant to = NOW.plus(Duration.ofHours(2));
        PageRequest pageRequest = PageRequest.of(1, 10);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FIELD_WORKER, 5L));
        when(reservationRepository.findOwnForCaller(
                1L, 5L, List.of(ReservationStatus.CONFIRMED), from, to, pageRequest))
                .thenReturn(new PageImpl<>(List.of(reservation), pageRequest, 11));

        PagedResponse<ReservationResponse> response =
                queryService.listMine(ReservationStatus.CONFIRMED, from, to, 1, 10);

        assertEquals(1, response.content().size());
        assertEquals(42L, response.content().getFirst().id());
        assertEquals(1, response.page());
        assertEquals(11, response.totalElements());
    }

    @Test
    @DisplayName("Lists municipality reservations for fleet operators")
    void listsMunicipalityReservationsForFleetOperators() {
        Reservation reservation = reservationEntity(42L, 5L, true);
        PageRequest pageRequest = PageRequest.of(0, 20);
        List<ReservationStatus> allStatuses = List.of(ReservationStatus.values());
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FLEET_OPERATOR, null));
        when(reservationRepository.findMunicipalityForCaller(
                1L, allStatuses, DEFAULT_FROM, DEFAULT_TO, pageRequest))
                .thenReturn(new PageImpl<>(List.of(reservation), pageRequest, 1));

        PagedResponse<ReservationResponse> response = queryService.listMine(null, null, null, 0, 20);

        assertEquals(1, response.content().size());
        assertEquals(42L, response.content().getFirst().id());
        verify(reservationRepository).findMunicipalityForCaller(
                eq(1L), eq(allStatuses), eq(DEFAULT_FROM), eq(DEFAULT_TO), eq(pageRequest));
    }

    @Test
    @DisplayName("Lists field worker reservations with open-ended period filters")
    void listsFieldWorkerReservationsWithOpenEndedPeriodFilters() {
        Reservation reservation = reservationEntity(42L, 5L, true);
        PageRequest pageRequest = PageRequest.of(0, 20);
        List<ReservationStatus> allStatuses = List.of(ReservationStatus.values());
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(1L, AppUserRole.FIELD_WORKER, 5L));
        when(reservationRepository.findOwnForCaller(
                1L, 5L, allStatuses, NOW, DEFAULT_TO, pageRequest))
                .thenReturn(new PageImpl<>(List.of(reservation), pageRequest, 1));
        when(reservationRepository.findOwnForCaller(
                1L, 5L, allStatuses, DEFAULT_FROM, NOW, pageRequest))
                .thenReturn(new PageImpl<>(List.of(), pageRequest, 0));

        PagedResponse<ReservationResponse> fromResponse = queryService.listMine(null, NOW, null, 0, 20);
        PagedResponse<ReservationResponse> toResponse = queryService.listMine(null, null, NOW, 0, 20);

        assertEquals(1, fromResponse.totalElements());
        assertEquals(0, toResponse.totalElements());
    }

    @Test
    @DisplayName("Rejects period filters whose from is not before to")
    void rejectsInvalidPeriodFiltersOnListMine() {
        assertThrows(InvalidReservationPeriodException.class,
                () -> queryService.listMine(null, NOW, NOW, 0, 20));
        assertThrows(InvalidReservationPeriodException.class,
                () -> queryService.listMine(null, NOW.plusSeconds(1), NOW, 0, 20));

        verifyNoInteractions(callerGuard, reservationRepository);
    }

    @Test
    @DisplayName("Rejects invalid paging parameters when listing caller reservations")
    void rejectsInvalidPagingOnListMine() {
        assertThrows(InvalidPagingException.class, () -> queryService.listMine(null, null, null, -1, 20));
        assertThrows(InvalidPagingException.class, () -> queryService.listMine(null, null, null, 0, 0));
        assertThrows(InvalidPagingException.class, () -> queryService.listMine(null, null, null, 0, 101));

        verifyNoInteractions(callerGuard, reservationRepository);
    }

    @Test
    @DisplayName("Cancels a confirmed reservation before the trip starts and records its history")
    void cancelsConfirmedReservationBeforeTripStarts() {
        Reservation reservation = cancellationFixture(ReservationStatus.CONFIRMED, VehicleStatus.AVAILABLE);
        when(reservationRepository.save(reservation)).thenReturn(reservation);

        ReservationResponse response = cancellationService.cancel(42L);

        assertEquals(ReservationStatus.CANCELLED, response.status());
        assertEquals(ReservationStatus.CANCELLED, reservation.getStatus());
        verify(reservationRepository).save(reservation);
        verify(statusHistoryService).record(reservation, ReservationStatus.CANCELLED);
        verify(paymentProcessor).releaseDeposit(reservation);
    }

    @Test
    @DisplayName("Releases the reserved vehicle when nothing else blocks it")
    void releasesReservedVehicleWhenNothingElseBlocksIt() {
        Reservation reservation = cancellationFixture(ReservationStatus.CONFIRMED, VehicleStatus.RESERVED);
        when(reservationRepository.existsActiveAtExcluding(eq(10L), eq(42L), eq(NOW), any()))
                .thenReturn(false);
        when(reservationRepository.save(reservation)).thenReturn(reservation);
        doAnswer(invocation -> {
            reservation.getVehicle().changeStatus(invocation.getArgument(1));
            return null;
        }).when(vehicleLifecycleService).changeStatus(any(Vehicle.class), any(VehicleStatus.class), any());

        cancellationService.cancel(42L);

        assertEquals(VehicleStatus.AVAILABLE, reservation.getVehicle().getStatus());
        verify(vehicleLifecycleService).changeStatus(
                reservation.getVehicle(), VehicleStatus.AVAILABLE, "Reservation cancelled");
    }

    @Test
    @DisplayName("Keeps the vehicle reserved when another active reservation still occupies it")
    void keepsVehicleReservedWhenAnotherReservationStillOccupiesIt() {
        Reservation reservation = cancellationFixture(ReservationStatus.CONFIRMED, VehicleStatus.RESERVED);
        when(reservationRepository.existsActiveAtExcluding(eq(10L), eq(42L), eq(NOW), any()))
                .thenReturn(true);
        when(reservationRepository.save(reservation)).thenReturn(reservation);

        cancellationService.cancel(42L);

        assertEquals(VehicleStatus.RESERVED, reservation.getVehicle().getStatus());
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Keeps a vehicle blocked by maintenance when a reservation is cancelled")
    void keepsVehicleBlockedByMaintenanceWhenCancelled() {
        Reservation reservation = cancellationFixture(ReservationStatus.CONFIRMED, VehicleStatus.MAINTENANCE);
        when(reservationRepository.save(reservation)).thenReturn(reservation);

        cancellationService.cancel(42L);

        assertEquals(VehicleStatus.MAINTENANCE, reservation.getVehicle().getStatus());
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Rejects cancellation when a trip is already active")
    void rejectsCancellationWhenTripIsActive() {
        Reservation reservation = cancellationFixture(ReservationStatus.IN_PROGRESS, VehicleStatus.IN_USE);

        ReservationNotCancellableException exception = assertThrows(
                ReservationNotCancellableException.class, () -> cancellationService.cancel(42L));

        assertEquals("Reservation cannot be cancelled after the trip has started", exception.getMessage());
        verify(reservationRepository, never()).save(any());
        verifyNoInteractions(statusHistoryService, vehicleLifecycleService);
    }

    @Test
    @DisplayName("Rejects cancellation when the vehicle is in use even if the reservation is confirmed")
    void rejectsCancellationWhenVehicleIsInUse() {
        cancellationFixture(ReservationStatus.CONFIRMED, VehicleStatus.IN_USE);

        assertThrows(ReservationNotCancellableException.class, () -> cancellationService.cancel(42L));

        verify(reservationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Rejects cancellation for an already finished reservation")
    void rejectsCancellationForFinishedReservation() {
        Reservation reservation = cancellationFixture(ReservationStatus.COMPLETED, VehicleStatus.AVAILABLE);

        ReservationNotCancellableException exception = assertThrows(
                ReservationNotCancellableException.class, () -> cancellationService.cancel(42L));

        assertEquals("Reservation is not cancellable in status COMPLETED", exception.getMessage());
        assertEquals(ReservationStatus.COMPLETED, reservation.getStatus());
        verify(reservationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Refuses another field worker cancelling someone else's reservation")
    void refusesAnotherFieldWorkerCancellingReservation() {
        Reservation reservation = reservationEntity(42L, 5L, true);
        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(99L);
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.of(reservation));

        assertThrows(ForbiddenOperationException.class, () -> cancellationService.cancel(42L));

        assertEquals(ReservationStatus.CONFIRMED, reservation.getStatus());
        verifyNoInteractions(statusHistoryService, vehicleLifecycleService);
    }

    @Test
    @DisplayName("Returns not found when cancelling a missing or foreign reservation")
    void returnsNotFoundWhenCancellingMissingOrForeignReservation() {
        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(5L);
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.empty());

        assertThrows(ReservationNotFoundException.class, () -> cancellationService.cancel(42L));

        verify(reservationRepository, never()).save(any());
        verifyNoInteractions(statusHistoryService, vehicleLifecycleService);
    }

    @Test
    @DisplayName("Propagates forbidden access when the caller cannot cancel reservations")
    void rejectsUnauthorizedCanceller() {
        when(callerGuard.requireFieldWorker())
                .thenThrow(new ForbiddenOperationException("Only field workers can create reservations"));

        assertThrows(ForbiddenOperationException.class, () -> cancellationService.cancel(42L));

        verifyNoInteractions(reservationRepository, statusHistoryService, vehicleLifecycleService);
    }

    private Reservation cancellationFixture(ReservationStatus status, VehicleStatus vehicleStatus) {
        Reservation reservation = reservationEntity(42L, 5L, true);
        reservation.getVehicle().changeStatus(vehicleStatus);
        ReflectionTestUtils.setField(reservation, "status", status);
        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(5L);
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(42L, 1L))
                .thenReturn(Optional.of(reservation));
        return reservation;
    }

    private Reservation reservationEntity(long reservationId, long ownerId, boolean withHub) {
        Municipality municipality = new Municipality("Aveiro");
        ReflectionTestUtils.setField(municipality, "id", 1L);
        Team team = new Team(municipality, "North");
        ReflectionTestUtils.setField(team, "id", 2L);
        VehicleType vehicleType = new VehicleType("Cargo Bike", 500, 100, 50, municipality);
        ReflectionTestUtils.setField(vehicleType, "id", 3L);
        Hub hub = null;
        if (withHub) {
            hub = new Hub(municipality, "Central Hub", 40.6, -8.6);
            ReflectionTestUtils.setField(hub, "id", 4L);
        }
        Vehicle vehicle = new Vehicle("MT-CB-01", vehicleType, hub, VehicleStatus.AVAILABLE, municipality);
        ReflectionTestUtils.setField(vehicle, "id", 10L);
        AppUser owner = new AppUser(municipality, team, "Paulo", "paulo", "hash", AppUserRole.FIELD_WORKER);
        owner.changeStatus(AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(owner, "id", ownerId);
        Reservation reservation = new Reservation(
                municipality,
                vehicle,
                owner,
                team,
                NOW.plus(Duration.ofMinutes(30)),
                NOW.plus(Duration.ofMinutes(90)),
                120,
                25,
                15);
        ReflectionTestUtils.setField(reservation, "id", reservationId);
        ReflectionTestUtils.setField(reservation, "createdAt", NOW);
        return reservation;
    }

    private Fixture stubValidImmediateFixture(double batteryLevel) {
        return stubValidImmediateFixture(batteryLevel, true);
    }

    private Fixture stubValidImmediateFixture(double batteryLevel, boolean cacheBatteryReading) {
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
        vehicle.updateTelemetryBattery(batteryLevel);
        AppUser user = new AppUser(municipality, team, "Paulo", "paulo", "hash", AppUserRole.FIELD_WORKER);
        user.changeStatus(AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(user, "id", 5L);

        if (cacheBatteryReading) {
            batteryTelemetryStore.update("Aveiro", "MT-CB-01", batteryLevel, NOW);
        }
        when(callerGuard.requireFieldWorker()).thenReturn(1L);
        when(callerGuard.requireCallerUserId()).thenReturn(5L);
        when(userRepository.findByMunicipality_IdAndId(1L, 5L)).thenReturn(Optional.of(user));
        when(vehicleRepository.findForReservation(10L, 1L)).thenReturn(Optional.of(vehicle));
        when(restrictionRepository.isRestricted(1L, 2L, 3L, 100L)).thenReturn(false);

        return new Fixture(vehicle);
    }

    private record Fixture(Vehicle vehicle) {
    }
}
