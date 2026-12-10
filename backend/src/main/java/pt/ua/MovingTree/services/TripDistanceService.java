package pt.ua.MovingTree.services;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.repositories.TelemetryEventRepository;

@Service
public class TripDistanceService {
    private static final double EARTH_RADIUS_KM = 6371.0088;
    private final TelemetryEventRepository telemetryEventRepository;

    public TripDistanceService(TelemetryEventRepository telemetryEventRepository) {
        this.telemetryEventRepository = telemetryEventRepository;
    }

    public BigDecimal distanceKm(Long vehicleId, Instant start, Instant end) {
        List<TelemetryEventEntity> events = telemetryEventRepository.findGpsBetween(vehicleId, start, end);
        if (events.size() < 2) {
            return BigDecimal.ZERO;
        }
        double total = 0;
        for (int i = 1; i < events.size(); i++) {
            var previous = events.get(i - 1).getPayload();
            var current = events.get(i).getPayload();
            total += haversine(
                    number(previous.get("latitude")), number(previous.get("longitude")),
                    number(current.get("latitude")), number(current.get("longitude")));
        }
        return BigDecimal.valueOf(total).setScale(3, RoundingMode.HALF_UP);
    }

    private double number(Object value) {
        return ((Number) value).doubleValue();
    }

    private double haversine(double lat1, double lon1, double lat2, double lon2) {
        double latitude = Math.toRadians(lat2 - lat1);
        double longitude = Math.toRadians(lon2 - lon1);
        double a = Math.sin(latitude / 2) * Math.sin(latitude / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(longitude / 2) * Math.sin(longitude / 2);
        return 2 * EARTH_RADIUS_KM * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
