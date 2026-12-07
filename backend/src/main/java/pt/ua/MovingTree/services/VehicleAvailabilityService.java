package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.ReservationPeriod;
import pt.ua.MovingTree.dtos.BookedIntervalResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityResponse;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.InvalidReservationPeriodException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class VehicleAvailabilityService {
    private static final List<ReservationStatus> BOOKED_STATUSES =
            List.of(ReservationStatus.CONFIRMED, ReservationStatus.IN_PROGRESS);

    private final VehicleRepository vehicleRepository;
    private final ReservationRepository reservationRepository;
    private final CallerGuard callerGuard;

    public VehicleAvailabilityService(
            VehicleRepository vehicleRepository,
            ReservationRepository reservationRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.reservationRepository = reservationRepository;
        this.callerGuard = callerGuard;
    }

    public VehicleAvailabilityResponse getAvailability(Long vehicleId, Instant from, Instant to) {
        if (from == null || to == null || !from.isBefore(to)) {
            throw new InvalidReservationPeriodException("Availability from must be before to");
        }
        Long municipalityId = callerGuard.requireFieldWorkerAccess();
        if (!vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(vehicleId, municipalityId)) {
            throw new VehicleNotFoundException(vehicleId);
        }
        List<ReservationPeriod> booked = reservationRepository.findBookedPeriods(
                vehicleId, from, to, BOOKED_STATUSES);
        return new VehicleAvailabilityResponse(vehicleId, from, to, mergeAndSort(booked, from, to));
    }

    private List<BookedIntervalResponse> mergeAndSort(
            List<ReservationPeriod> periods, Instant from, Instant to) {
        List<BookedIntervalResponse> clipped = periods.stream()
                .filter(period -> period.startAt().isBefore(to) && period.endAt().isAfter(from))
                .map(period -> new BookedIntervalResponse(
                        period.startAt().isBefore(from) ? from : period.startAt(),
                        period.endAt().isAfter(to) ? to : period.endAt()))
                .sorted(Comparator.comparing(BookedIntervalResponse::startAt)
                        .thenComparing(BookedIntervalResponse::endAt))
                .toList();

        List<BookedIntervalResponse> merged = new ArrayList<>();
        for (BookedIntervalResponse next : clipped) {
            if (merged.isEmpty()) {
                merged.add(next);
                continue;
            }
            BookedIntervalResponse last = merged.getLast();
            if (!next.startAt().isAfter(last.endAt())) {
                Instant latestEnd = next.endAt().isAfter(last.endAt()) ? next.endAt() : last.endAt();
                merged.set(merged.size() - 1, new BookedIntervalResponse(last.startAt(), latestEnd));
            } else {
                merged.add(next);
            }
        }
        return List.copyOf(merged);
    }
}
