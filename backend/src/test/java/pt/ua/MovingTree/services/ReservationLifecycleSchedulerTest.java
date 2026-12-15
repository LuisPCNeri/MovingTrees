package pt.ua.MovingTree.services;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.ReservationRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Reservation lifecycle scheduler tests")
class ReservationLifecycleSchedulerTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private VehicleLifecycleService vehicleLifecycleService;
    @Mock
    private ReservationStatusHistoryService statusHistoryService;
    @Mock
    private TripPaymentProcessor paymentProcessor;

    private ReservationLifecycleScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new ReservationLifecycleScheduler(
                reservationRepository, vehicleLifecycleService, statusHistoryService, paymentProcessor, FIXED_CLOCK);
    }

    @Test
    @DisplayName("Expires an uncollected reservation just after the pickup limit and releases the vehicle")
    void expiresUncollectedReservationJustAfterPickupLimit() {
        Reservation reservation = reservation(
                ReservationStatus.CONFIRMED, NOW.minus(Duration.ofMinutes(16)), 15, VehicleStatus.RESERVED);
        when(reservationRepository.findConfirmedStartedAtOrBefore(NOW)).thenReturn(List.of(reservation));
        when(reservationRepository.existsActiveAtExcluding(eq(10L), eq(42L), eq(NOW), any()))
                .thenReturn(false);

        scheduler.processReservationWindows();

        verify(reservation).expire();
        verify(reservationRepository).save(reservation);
        verify(statusHistoryService).record(reservation, ReservationStatus.EXPIRED);
        verify(paymentProcessor).releaseDeposit(reservation);
        verify(vehicleLifecycleService)
                .changeStatus(reservation.getVehicle(), VehicleStatus.AVAILABLE, "Reservation expired");
    }

    @Test
    @DisplayName("Does not expire a reservation just before the pickup limit")
    void doesNotExpireReservationJustBeforePickupLimit() {
        Reservation reservation = reservation(
                ReservationStatus.CONFIRMED, NOW.minus(Duration.ofMinutes(14)), 15, VehicleStatus.RESERVED);
        when(reservationRepository.findConfirmedStartedAtOrBefore(NOW)).thenReturn(List.of(reservation));

        scheduler.synchronize(NOW);

        verify(reservation, never()).expire();
        verifyNoInteractions(statusHistoryService, vehicleLifecycleService);
    }

    @Test
    @DisplayName("Ignores started trips even when the pickup limit has passed")
    void ignoresStartedTrips() {
        Reservation reservation = reservation(
                ReservationStatus.IN_PROGRESS, NOW.minus(Duration.ofHours(1)), 15, VehicleStatus.IN_USE);
        when(reservationRepository.findConfirmedStartedAtOrBefore(NOW)).thenReturn(List.of(reservation));

        scheduler.synchronize(NOW);

        verify(reservation, never()).expire();
        verifyNoInteractions(statusHistoryService, vehicleLifecycleService);
    }

    @Test
    @DisplayName("Keeps the vehicle reserved when another active reservation still occupies it")
    void keepsVehicleReservedWhenAnotherActiveReservationExists() {
        Reservation reservation = reservation(
                ReservationStatus.CONFIRMED, NOW.minus(Duration.ofMinutes(16)), 15, VehicleStatus.RESERVED);
        when(reservationRepository.findConfirmedStartedAtOrBefore(NOW)).thenReturn(List.of(reservation));
        when(reservationRepository.existsActiveAtExcluding(eq(10L), eq(42L), eq(NOW), any()))
                .thenReturn(true);

        scheduler.synchronize(NOW);

        verify(reservation).expire();
        verify(statusHistoryService).record(reservation, ReservationStatus.EXPIRED);
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Does not release a vehicle blocked by maintenance when a reservation expires")
    void doesNotReleaseVehicleInMaintenance() {
        Reservation reservation = reservation(
                ReservationStatus.CONFIRMED, NOW.minus(Duration.ofMinutes(16)), 15, VehicleStatus.MAINTENANCE);
        when(reservationRepository.findConfirmedStartedAtOrBefore(NOW)).thenReturn(List.of(reservation));

        scheduler.synchronize(NOW);

        verify(reservation).expire();
        verify(vehicleLifecycleService, never()).changeStatus(any(), any(), any());
    }

    @Test
    @DisplayName("Ignores reservations that are no longer confirmed")
    void ignoresReservationsThatAreNoLongerConfirmed() {
        Reservation reservation = reservation(
                ReservationStatus.EXPIRED, NOW.minus(Duration.ofHours(1)), 15, VehicleStatus.AVAILABLE);
        when(reservationRepository.findConfirmedStartedAtOrBefore(NOW)).thenReturn(List.of(reservation));

        scheduler.synchronize(NOW);

        verify(reservation, never()).expire();
        verifyNoInteractions(statusHistoryService, vehicleLifecycleService);
    }

    @Test
    @DisplayName("Completes a confirmed reservation whose window ended and records its history")
    void completesEndedReservation() {
        Reservation reservation = reservation(
                ReservationStatus.CONFIRMED, NOW.minus(Duration.ofHours(2)), 15, VehicleStatus.RESERVED);
        when(reservationRepository.findConfirmedEndedAt(NOW)).thenReturn(List.of(reservation));
        when(reservationRepository.existsActiveAtExcluding(eq(10L), eq(42L), eq(NOW), any()))
                .thenReturn(false);

        scheduler.synchronize(NOW);

        verify(reservation).complete();
        verify(statusHistoryService).record(reservation, ReservationStatus.COMPLETED);
        verify(vehicleLifecycleService)
                .changeStatus(reservation.getVehicle(), VehicleStatus.AVAILABLE, "Reservation window ended");
    }

    @Test
    @DisplayName("Reserves the vehicle when a confirmed reservation window starts")
    void reservesVehicleWhenWindowStarts() {
        Reservation reservation = reservation(
                ReservationStatus.CONFIRMED, NOW.minus(Duration.ofMinutes(1)), 15, VehicleStatus.AVAILABLE);
        when(reservationRepository.findConfirmedInProgressAt(NOW)).thenReturn(List.of(reservation));

        scheduler.synchronize(NOW);

        verify(vehicleLifecycleService)
                .changeStatus(reservation.getVehicle(), VehicleStatus.RESERVED, "Reservation window started");
    }

    private Reservation reservation(
            ReservationStatus status, Instant startAt, int pickupWindowMinutes, VehicleStatus vehicleStatus) {
        Vehicle vehicle = mock(Vehicle.class);
        lenient().when(vehicle.getId()).thenReturn(10L);
        lenient().when(vehicle.getStatus()).thenReturn(vehicleStatus);
        Reservation reservation = mock(Reservation.class);
        lenient().when(reservation.getId()).thenReturn(42L);
        lenient().when(reservation.getStatus()).thenReturn(status);
        lenient().when(reservation.getVehicle()).thenReturn(vehicle);
        lenient().when(reservation.getStartAt()).thenReturn(startAt);
        lenient().when(reservation.getPickupWindowMinutesSnapshot()).thenReturn(pickupWindowMinutes);
        return reservation;
    }
}
