package pt.ua.MovingTree.services.telemetry;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.TelemetryHistoryItem;
import pt.ua.MovingTree.dtos.TelemetryHistoryResponse;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.InvalidTelemetryRangeException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.TelemetryHistoryRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class TelemetryHistoryService {
    public static final int MAX_PAGE_SIZE = 100;
    private static final Duration RAW_RANGE = Duration.ofHours(1);

    private final VehicleRepository vehicleRepository;
    private final TelemetryHistoryRepository historyRepository;
    private final CallerGuard callerGuard;

    public TelemetryHistoryService(
            VehicleRepository vehicleRepository,
            TelemetryHistoryRepository historyRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.historyRepository = historyRepository;
        this.callerGuard = callerGuard;
    }

    public TelemetryHistoryResponse history(
            Long vehicleId,
            Instant from,
            Instant to,
            TelemetryEventType type,
            int page,
            int size) {
        validatePaging(page, size);
        if (from == null || to == null || !from.isBefore(to)) {
            throw new InvalidTelemetryRangeException("from must be before to");
        }
        Long municipalityId = callerGuard.requireFleetOperator();
        if (!vehicleRepository.existsByIdAndMunicipality_IdAndDeletedFalse(vehicleId, municipalityId)) {
            throw new VehicleNotFoundException(vehicleId);
        }

        String bucket = bucketFor(Duration.between(from, to));
        if (bucket == null) {
            List<TelemetryHistoryItem> events = historyRepository.findEvents(
                    vehicleId, from, to, type, page, size);
            long total = historyRepository.countEvents(vehicleId, from, to, type);
            return new TelemetryHistoryResponse(
                    false, null, page(events, page, size, total));
        }

        List<TelemetryHistoryItem> events = historyRepository.findAggregated(
                vehicleId, from, to, type, bucket, page, size);
        long total = historyRepository.countAggregated(vehicleId, from, to, type, bucket);
        return new TelemetryHistoryResponse(
                true, bucket, page(events, page, size, total));
    }

    private String bucketFor(Duration range) {
        if (range.compareTo(RAW_RANGE) <= 0) {
            return null;
        }
        if (range.compareTo(Duration.ofHours(24)) <= 0) {
            return "5 minutes";
        }
        if (range.compareTo(Duration.ofDays(7)) <= 0) {
            return "1 hour";
        }
        return "1 day";
    }

    private void validatePaging(int page, int size) {
        if (page < 0) {
            throw new InvalidPagingException("page must be greater than or equal to 0");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new InvalidPagingException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private <T> PagedResponse<T> page(List<T> content, int page, int size, long total) {
        int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PagedResponse<>(content, page, size, total, totalPages);
    }
}
