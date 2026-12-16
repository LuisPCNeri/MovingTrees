package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.ReservationNotFoundException;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class ReservationQueryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;
    private static final Instant PERIOD_START = Instant.EPOCH;
    private static final Instant PERIOD_END = Instant.parse("9999-12-31T23:59:59Z");

    private final ReservationRepository reservationRepository;
    private final CallerGuard callerGuard;

    public ReservationQueryService(ReservationRepository reservationRepository, CallerGuard callerGuard) {
        this.reservationRepository = reservationRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<ReservationResponse> listMine(
            ReservationStatus status, Instant from, Instant to, int page, int size) {
        Paging.validate(page, size);
        validatePeriod(from, to);

        CallerGuard.CallerIdentity caller = callerGuard.requireReservationViewer();
        List<ReservationStatus> statuses =
                status == null ? List.of(ReservationStatus.values()) : List.of(status);
        Instant effectiveFrom = from == null ? PERIOD_START : from;
        Instant effectiveTo = to == null ? PERIOD_END : to;
        PageRequest pageRequest = PageRequest.of(page, size);
        Page<Reservation> reservations = caller.role() == AppUserRole.FIELD_WORKER
                ? reservationRepository.findOwnForCaller(
                        caller.municipalityId(), caller.userId(), statuses, effectiveFrom, effectiveTo, pageRequest)
                : reservationRepository.findMunicipalityForCaller(
                        caller.municipalityId(), statuses, effectiveFrom, effectiveTo, pageRequest);

        return PagedResponse.from(reservations.map(ReservationResponse::from));
    }

    public ReservationResponse getById(Long id) {
        CallerGuard.CallerIdentity caller = callerGuard.requireReservationViewer();
        Reservation reservation = reservationRepository
                .findWithDetailsByIdAndMunicipality_Id(id, caller.municipalityId())
                .orElseThrow(() -> new ReservationNotFoundException(id));
        if (caller.role() == AppUserRole.FIELD_WORKER
                && !reservation.getUser().getId().equals(caller.userId())) {
            throw new ForbiddenOperationException("You do not have permission to view this reservation");
        }
        return ReservationResponse.from(reservation);
    }

    private void validatePeriod(Instant from, Instant to) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidReservationPeriodException("Reservation period from must be before to");
        }
    }
}
