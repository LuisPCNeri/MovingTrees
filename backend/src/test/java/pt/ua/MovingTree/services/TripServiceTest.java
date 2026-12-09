package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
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
}
