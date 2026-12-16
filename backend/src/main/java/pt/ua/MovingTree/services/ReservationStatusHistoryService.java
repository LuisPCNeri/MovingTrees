package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.ReservationStatusHistoryResponse;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.entities.ReservationEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.repositories.ReservationEventRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class ReservationStatusHistoryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final ReservationRepository reservationRepository;
    private final ReservationEventRepository eventRepository;
    private final CallerGuard callerGuard;

    public ReservationStatusHistoryService(
            ReservationRepository reservationRepository,
            ReservationEventRepository eventRepository,
            CallerGuard callerGuard) {
        this.reservationRepository = reservationRepository;
        this.eventRepository = eventRepository;
        this.callerGuard = callerGuard;
    }

    public ReservationEvent record(Reservation reservation, ReservationStatus status) {
        return eventRepository.save(new ReservationEvent(reservation, status));
    }

    @Transactional(readOnly = true)
    public PagedResponse<ReservationStatusHistoryResponse> list(Long reservationId, int page, int size) {
        Paging.validate(page, size);
        CallerGuard.CallerIdentity caller = callerGuard.requireReservationViewer();
        Reservation reservation = reservationRepository
                .findWithDetailsByIdAndMunicipality_Id(reservationId, caller.municipalityId())
                .orElseThrow(() -> new ReservationNotFoundException(reservationId));
        if (caller.role() == AppUserRole.FIELD_WORKER
                && !reservation.getUser().getId().equals(caller.userId())) {
            throw new ForbiddenOperationException("You do not have permission to view this reservation");
        }
        Page<ReservationStatusHistoryResponse> history = eventRepository
                .findByReservation_IdOrderByOccurredAtAscIdAsc(reservationId, PageRequest.of(page, size))
                .map(ReservationStatusHistoryResponse::from);
        return PagedResponse.from(history);
    }
}
