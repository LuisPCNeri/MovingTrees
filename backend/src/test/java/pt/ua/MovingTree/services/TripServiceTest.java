package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.TripNotFoundException;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Trip service tests")
class TripServiceTest {
    private static final Instant FROM = Instant.parse("2030-01-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2030-01-08T00:00:00Z");
    private static final Instant DEFAULT_FROM = Instant.EPOCH;
    private static final Instant DEFAULT_TO = Instant.parse("9999-12-31T23:59:59Z");

    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private CallerGuard callerGuard;

    private TripService service;

    @BeforeEach
    void setUp() {
        service = new TripService(reservationRepository, callerGuard);
        lenient().when(callerGuard.requireFieldWorkerTripViewer()).thenReturn(
                new CallerGuard.CallerIdentity(7L, AppUserRole.FIELD_WORKER, 42L));
        lenient().when(reservationRepository.findTripsForCaller(
                any(), any(), any(), any(Instant.class), any(Instant.class), any(Long.class), any()))
                .thenReturn(new PageImpl<>(List.of()));
    }

    @Test
    @DisplayName("Groups active and past statuses when no status filter is provided")
    void groupsActiveAndPastTripsByDefault() {
        service.listMine(null, null, null, null, 0, 20);

        verify(reservationRepository).findTripsForCaller(
                org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.eq(List.of(ReservationStatus.IN_PROGRESS, ReservationStatus.COMPLETED)),
                org.mockito.ArgumentMatchers.eq(DEFAULT_FROM),
                org.mockito.ArgumentMatchers.eq(DEFAULT_TO),
                org.mockito.ArgumentMatchers.eq(-1L),
                any());
    }

    @Test
    @DisplayName("Maps ACTIVE and PAST filters to their trip lifecycle statuses")
    void mapsTripStatusFilters() {
        service.listMine(TripStatus.ACTIVE, null, null, null, 0, 20);
        verify(reservationRepository).findTripsForCaller(
                org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.eq(List.of(ReservationStatus.IN_PROGRESS)),
                org.mockito.ArgumentMatchers.eq(DEFAULT_FROM), org.mockito.ArgumentMatchers.eq(DEFAULT_TO),
                org.mockito.ArgumentMatchers.eq(-1L), any());

        service.listMine(TripStatus.PAST, null, null, null, 0, 20);
        verify(reservationRepository).findTripsForCaller(
                org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.eq(List.of(ReservationStatus.COMPLETED)),
                org.mockito.ArgumentMatchers.eq(DEFAULT_FROM), org.mockito.ArgumentMatchers.eq(DEFAULT_TO),
                org.mockito.ArgumentMatchers.eq(-1L), any());
    }

    @Test
    @DisplayName("Passes period and hub filters and sorts newest trips first")
    void appliesFiltersAndOrdering() {
        service.listMine(TripStatus.PAST, FROM, TO, 9L, 2, 5);

        verify(reservationRepository).findTripsForCaller(
                org.mockito.ArgumentMatchers.eq(7L), org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.eq(List.of(ReservationStatus.COMPLETED)),
                org.mockito.ArgumentMatchers.eq(FROM), org.mockito.ArgumentMatchers.eq(TO),
                org.mockito.ArgumentMatchers.eq(9L),
                org.mockito.ArgumentMatchers.eq(PageRequest.of(2, 5,
                        Sort.by(Sort.Order.desc("startAt"), Sort.Order.desc("id")))));
    }

    @Test
    @DisplayName("Rejects a reversed period before querying trips")
    void rejectsReversedPeriod() {
        assertThrows(InvalidReservationPeriodException.class,
                () -> service.listMine(null, TO, FROM, null, 0, 20));
    }

    @Test
    @DisplayName("Returns deposit, overtime, and their sum for a trip")
    void returnsTripChargeTotal() {
        Reservation trip = trip(91L, 42L, new BigDecimal("12.50"), new BigDecimal("3.25"));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(91L, 7L))
                .thenReturn(Optional.of(trip));

        var charges = service.getCharges(91L);

        assertEquals(91L, charges.tripId());
        assertEquals(new BigDecimal("12.50"), charges.deposit());
        assertEquals(new BigDecimal("3.25"), charges.overtime());
        assertEquals(new BigDecimal("15.75"), charges.total());
    }

    @Test
    @DisplayName("Returns zero total for a trip without charges")
    void returnsZeroForTripWithoutCharges() {
        Reservation trip = trip(92L, 42L, BigDecimal.ZERO, BigDecimal.ZERO);
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(92L, 7L))
                .thenReturn(Optional.of(trip));

        var charges = service.getCharges(92L);

        assertEquals(BigDecimal.ZERO, charges.deposit());
        assertEquals(BigDecimal.ZERO, charges.overtime());
        assertEquals(BigDecimal.ZERO, charges.total());
    }

    @Test
    @DisplayName("Returns 404 for an unknown trip")
    void returnsNotFoundForUnknownTrip() {
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(93L, 7L))
                .thenReturn(Optional.empty());

        assertThrows(TripNotFoundException.class, () -> service.getCharges(93L));
    }

    @Test
    @DisplayName("Rejects charge access to another worker's trip")
    void rejectsAnotherWorkersTrip() {
        Reservation trip = trip(94L, 43L, BigDecimal.ZERO, BigDecimal.ZERO);
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(94L, 7L))
                .thenReturn(Optional.of(trip));

        assertThrows(ForbiddenOperationException.class, () -> service.getCharges(94L));
    }

    @Test
    @DisplayName("Hides reservations that have not become trips")
    void hidesNonTripReservationCharges() {
        Reservation reservation = trip(95L, 42L, BigDecimal.ZERO, BigDecimal.ZERO);
        when(reservation.getStatus()).thenReturn(ReservationStatus.CONFIRMED);
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(95L, 7L))
                .thenReturn(Optional.of(reservation));

        assertThrows(TripNotFoundException.class, () -> service.getCharges(95L));
        verify(reservationRepository).findWithDetailsByIdAndMunicipality_Id(95L, 7L);
    }

    private Reservation trip(Long id, Long userId, BigDecimal deposit, BigDecimal overtime) {
        Reservation trip = mock(Reservation.class);
        AppUser user = mock(AppUser.class);
        lenient().when(trip.getId()).thenReturn(id);
        lenient().when(trip.getUser()).thenReturn(user);
        lenient().when(user.getId()).thenReturn(userId);
        lenient().when(trip.getStatus()).thenReturn(ReservationStatus.COMPLETED);
        lenient().when(trip.getDepositCharge()).thenReturn(deposit);
        lenient().when(trip.getOvertimeCharge()).thenReturn(overtime);
        return trip;
    }
}
