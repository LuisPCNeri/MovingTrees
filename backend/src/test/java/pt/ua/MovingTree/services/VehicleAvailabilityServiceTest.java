package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.domain.ReservationPeriod;
import pt.ua.MovingTree.dtos.BookedIntervalResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityResponse;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Vehicle availability service tests")
class VehicleAvailabilityServiceTest {
    private static final Instant FROM = Instant.parse("2030-01-01T09:00:00Z");
    private static final Instant TO = Instant.parse("2030-01-01T17:00:00Z");

    @Mock
    private VehicleRepository vehicleRepository;
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private CallerGuard callerGuard;

    private VehicleAvailabilityService service;

    @BeforeEach
    void setUp() {
        service = new VehicleAvailabilityService(vehicleRepository, reservationRepository, callerGuard);
    }

    @Test
    @DisplayName("Sorts and merges overlapping, contained, and adjacent booked intervals")
    @Requirement("MT-37")
    void mergesAndSortsIntervals() {
        when(callerGuard.requireFieldWorkerAccess()).thenReturn(1L);
        when(vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(10L, 1L)).thenReturn(true);
        when(reservationRepository.findBookedPeriods(
                eq(10L),
                eq(FROM),
                eq(TO),
                eq(List.of(ReservationStatus.CONFIRMED, ReservationStatus.IN_PROGRESS))))
                .thenReturn(List.of(
                        period("14:00", "15:00"),
                        period("10:00", "11:00"),
                        period("09:00", "10:00"),
                        period("12:30", "13:00"),
                        period("12:00", "13:30"),
                        period("13:15", "14:15")));

        VehicleAvailabilityResponse response = service.getAvailability(10L, FROM, TO);

        assertEquals(10L, response.vehicleId());
        assertEquals(FROM, response.from());
        assertEquals(TO, response.to());
        assertEquals(
                List.of(
                        interval("09:00", "11:00"),
                        interval("12:00", "15:00")),
                response.bookedIntervals());
    }

    @Test
    @DisplayName("Clips intervals extending beyond the requested range and drops non-overlapping ones")
    @Requirement("MT-37")
    void clipsIntervalsToRequestedRange() {
        when(callerGuard.requireFieldWorkerAccess()).thenReturn(1L);
        when(vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(10L, 1L)).thenReturn(true);
        when(reservationRepository.findBookedPeriods(eq(10L), eq(FROM), eq(TO), any()))
                .thenReturn(List.of(
                        period("07:00", "09:00"),
                        period("08:00", "10:30"),
                        period("16:30", "19:00"),
                        period("17:00", "18:00")));

        VehicleAvailabilityResponse response = service.getAvailability(10L, FROM, TO);

        assertEquals(
                List.of(
                        interval("09:00", "10:30"),
                        interval("16:30", "17:00")),
                response.bookedIntervals());
    }

    @Test
    @DisplayName("Returns an empty list when no active reservations overlap the range")
    @Requirement("MT-37")
    void returnsEmptyBookedIntervals() {
        when(callerGuard.requireFieldWorkerAccess()).thenReturn(1L);
        when(vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(10L, 1L)).thenReturn(true);
        when(reservationRepository.findBookedPeriods(eq(10L), eq(FROM), eq(TO), any()))
                .thenReturn(List.of());

        VehicleAvailabilityResponse response = service.getAvailability(10L, FROM, TO);

        assertEquals(List.of(), response.bookedIntervals());
    }

    @Test
    @DisplayName("Rejects null, zero-length, and reversed ranges before querying")
    void rejectsInvalidDateRanges() {
        assertThrows(InvalidReservationPeriodException.class, () -> service.getAvailability(10L, null, TO));
        assertThrows(InvalidReservationPeriodException.class, () -> service.getAvailability(10L, FROM, null));
        assertThrows(InvalidReservationPeriodException.class, () -> service.getAvailability(10L, FROM, FROM));
        assertThrows(InvalidReservationPeriodException.class, () -> service.getAvailability(10L, TO, FROM));

        verifyNoInteractions(callerGuard, vehicleRepository, reservationRepository);
    }

    @Test
    @DisplayName("Propagates forbidden access when caller is not a field worker")
    void rejectsUnauthorizedCaller() {
        when(callerGuard.requireFieldWorkerAccess())
                .thenThrow(new ForbiddenOperationException("Only field workers can access vehicle availability"));

        assertThrows(ForbiddenOperationException.class, () -> service.getAvailability(10L, FROM, TO));

        verifyNoInteractions(vehicleRepository, reservationRepository);
    }

    @Test
    @DisplayName("Rejects missing, soft-deleted, or foreign-municipality vehicle")
    void rejectsUnavailableVehicleLookup() {
        when(callerGuard.requireFieldWorkerAccess()).thenReturn(1L);
        when(vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(10L, 1L)).thenReturn(false);

        assertThrows(VehicleNotFoundException.class, () -> service.getAvailability(10L, FROM, TO));

        verify(reservationRepository, never()).findBookedPeriods(any(), any(), any(), any());
    }

    private static ReservationPeriod period(String startHourMinute, String endHourMinute) {
        return new ReservationPeriod(at(startHourMinute), at(endHourMinute));
    }

    private static BookedIntervalResponse interval(String startHourMinute, String endHourMinute) {
        return new BookedIntervalResponse(at(startHourMinute), at(endHourMinute));
    }

    private static Instant at(String hourMinute) {
        return Instant.parse("2030-01-01T" + hourMinute + ":00Z");
    }
}
