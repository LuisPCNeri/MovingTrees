package pt.ua.MovingTree.dtos;

import java.time.Instant;
import java.util.List;

public record VehicleAvailabilityResponse(
        Long vehicleId,
        Instant from,
        Instant to,
        List<BookedIntervalResponse> bookedIntervals) {
}
