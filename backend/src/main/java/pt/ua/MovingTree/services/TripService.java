package pt.ua.MovingTree.services;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.TripChargesResponse;
import pt.ua.MovingTree.dtos.TripResponse;
import pt.ua.MovingTree.enums.TripStatus;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.InvalidTripFilterException;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.TripNotFoundException;
import pt.ua.MovingTree.repositories.TripRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class TripService {
    private static final Instant PERIOD_START = Instant.EPOCH;
    private static final Instant PERIOD_END = Instant.parse("9999-12-31T23:59:59Z");
    private static final long NO_HUB_FILTER = -1L;

    private final TripRepository tripRepository;
    private final CallerGuard callerGuard;

    public TripService(TripRepository tripRepository, CallerGuard callerGuard) {
        this.tripRepository = tripRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<TripResponse> listMine(
            TripStatus status, Instant from, Instant to, Long hubId, int page, int size) {
        Paging.validate(page, size);
        if (from != null && to != null && !from.isBefore(to)) {
            throw new InvalidReservationPeriodException("Trip period from must be before to");
        }
        if (hubId != null && hubId < 1) {
            throw new InvalidTripFilterException("hubId must be a positive integer");
        }

        CallerGuard.CallerIdentity caller = callerGuard.requireFieldWorkerTripViewer();
        PageRequest pageRequest = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("startedAt"), Sort.Order.desc("id")));
        Page<TripResponse> trips = tripRepository.findForCaller(
                        caller.municipalityId(),
                        caller.userId(),
                        status,
                        from == null ? PERIOD_START : from,
                        to == null ? PERIOD_END : to,
                        hubId == null ? NO_HUB_FILTER : hubId,
                        pageRequest)
                .map(TripResponse::from);
        return PagedResponse.from(trips);
    }

    public TripChargesResponse getCharges(Long tripId) {
        CallerGuard.CallerIdentity caller = callerGuard.requireFieldWorkerTripViewer();
        var trip = tripRepository.findWithDetailsByIdAndMunicipality_Id(tripId, caller.municipalityId())
                .orElseThrow(() -> new TripNotFoundException(tripId));
        if (!trip.getUser().getId().equals(caller.userId())) {
            throw new ForbiddenOperationException("You do not have permission to view this trip");
        }
        return TripChargesResponse.from(
                tripId,
                trip.getReservation().getDepositCharge(),
                trip.getReservation().getOvertimeCharge());
    }
}
