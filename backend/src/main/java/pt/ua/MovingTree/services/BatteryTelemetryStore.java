package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import org.springframework.stereotype.Component;

@Component
public class BatteryTelemetryStore {
    private final ConcurrentMap<VehicleKey, BatteryReading> readings = new ConcurrentHashMap<>();

    public void update(String municipality, String vehicleSerial, double level, Instant reportedAt) {
        VehicleKey key = new VehicleKey(municipality, vehicleSerial);
        readings.compute(key, (ignored, current) -> current == null || reportedAt.isAfter(current.reportedAt())
                ? new BatteryReading(level, reportedAt)
                : current);
    }

    public Optional<BatteryReading> latest(String municipality, String vehicleSerial) {
        return Optional.ofNullable(readings.get(new VehicleKey(municipality, vehicleSerial)));
    }

    public record BatteryReading(double level, Instant reportedAt) {
    }

    private record VehicleKey(String municipality, String vehicleSerial) {
    }
}
