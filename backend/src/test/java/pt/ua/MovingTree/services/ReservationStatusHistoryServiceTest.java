package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.ReservationStatusHistoryResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.ReservationEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.repositories.ReservationEventRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Reservation status history service tests")
class ReservationStatusHistoryServiceTest {
    @Mock
    private ReservationRepository reservationRepository;
    @Mock
    private ReservationEventRepository eventRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private ReservationStatusHistoryService service;

    @Test
    @DisplayName("Returns a paged status history in repository order")
    @Requirement("MT-38")
    void returnsPagedStatusHistoryInRepositoryOrder() {
        Reservation reservation = mock(Reservation.class);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(10L, AppUserRole.FLEET_OPERATOR, 99L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(7L, 10L))
                .thenReturn(Optional.of(reservation));
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        ReservationEvent first = event(1L, ReservationStatus.CONFIRMED, "2026-01-01T08:00:00Z");
        ReservationEvent second = event(2L, ReservationStatus.CANCELLED, "2026-01-01T08:30:00Z");
        when(eventRepository.findByReservation_IdOrderByOccurredAtAscIdAsc(eq(7L), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(first, second), PageRequest.of(1, 2), 5));

        PagedResponse<ReservationStatusHistoryResponse> response = service.list(7L, 1, 2);

        assertEquals(1, response.page());
        assertEquals(2, response.size());
        assertEquals(5, response.totalElements());
        assertEquals(3, response.totalPages());
        assertEquals(List.of(1L, 2L),
                response.content().stream().map(ReservationStatusHistoryResponse::id).toList());
        assertEquals(ReservationStatus.CONFIRMED, response.content().getFirst().status());
        assertEquals(ReservationStatus.CANCELLED, response.content().get(1).status());
        assertEquals(1, pageable.getValue().getPageNumber());
        assertEquals(2, pageable.getValue().getPageSize());
        verify(callerGuard).requireReservationViewer();
    }

    @Test
    @DisplayName("Allows fleet operators to consult another worker's reservation history")
    void allowsFleetOperatorToConsultHistory() {
        Reservation reservation = mock(Reservation.class);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(10L, AppUserRole.FLEET_OPERATOR, 99L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(7L, 10L))
                .thenReturn(Optional.of(reservation));
        when(eventRepository.findByReservation_IdOrderByOccurredAtAscIdAsc(eq(7L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));

        PagedResponse<ReservationStatusHistoryResponse> response = service.list(7L, 0, 20);

        assertEquals(0, response.totalElements());
    }

    @Test
    @DisplayName("Returns not found for an unknown or foreign reservation without querying history")
    void returnsNotFoundForUnknownOrForeignReservation() {
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(10L, AppUserRole.FIELD_WORKER, 5L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(99L, 10L))
                .thenReturn(Optional.empty());

        ReservationNotFoundException exception = assertThrows(
                ReservationNotFoundException.class, () -> service.list(99L, 0, 20));

        assertEquals("Reservation not found: 99", exception.getMessage());
        verifyNoInteractions(eventRepository);
    }

    @Test
    @DisplayName("Refuses another field worker consulting someone else's reservation history")
    void refusesAnotherFieldWorkersHistory() {
        Reservation reservation = reservationOwnedBy(5L);
        when(callerGuard.requireReservationViewer())
                .thenReturn(new CallerGuard.CallerIdentity(10L, AppUserRole.FIELD_WORKER, 99L));
        when(reservationRepository.findWithDetailsByIdAndMunicipality_Id(7L, 10L))
                .thenReturn(Optional.of(reservation));

        ForbiddenOperationException exception = assertThrows(
                ForbiddenOperationException.class, () -> service.list(7L, 0, 20));

        assertEquals("You do not have permission to view this reservation", exception.getMessage());
        verifyNoInteractions(eventRepository);
    }

    @Test
    @DisplayName("Propagates forbidden access when the caller is not a reservation viewer")
    void rejectsUnauthorizedReservationViewer() {
        when(callerGuard.requireReservationViewer())
                .thenThrow(new ForbiddenOperationException("Forbidden"));

        assertThrows(ForbiddenOperationException.class, () -> service.list(7L, 0, 20));

        verifyNoInteractions(reservationRepository, eventRepository);
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101"})
    @DisplayName("Rejects invalid paging before resolving the caller or reservation")
    void rejectsInvalidPaging(int page, int size) {
        assertThrows(InvalidPagingException.class, () -> service.list(7L, page, size));

        verifyNoInteractions(callerGuard, reservationRepository, eventRepository);
    }

    @Test
    @DisplayName("Records a reservation status event")
    @Requirement("MT-38")
    void recordsReservationStatusEvent() {
        Reservation reservation = mock(Reservation.class);
        when(eventRepository.save(any(ReservationEvent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ReservationEvent event = service.record(reservation, ReservationStatus.EXPIRED);

        assertSame(reservation, event.getReservation());
        assertEquals(ReservationStatus.EXPIRED, event.getStatus());
        verify(eventRepository).save(any(ReservationEvent.class));
    }

    private Reservation reservationOwnedBy(long ownerId) {
        AppUser owner = mock(AppUser.class);
        when(owner.getId()).thenReturn(ownerId);
        Reservation reservation = mock(Reservation.class);
        when(reservation.getUser()).thenReturn(owner);
        return reservation;
    }

    private ReservationEvent event(long id, ReservationStatus status, String occurredAt) {
        ReservationEvent event = new ReservationEvent(null, status);
        ReflectionTestUtils.setField(event, "id", id);
        ReflectionTestUtils.setField(event, "occurredAt", Instant.parse(occurredAt));
        return event;
    }
}
