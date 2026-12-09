package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.enums.VehicleStatus;

public record LiveVehicleResponse(
        Long id,
        String uniqueSerial,
        VehicleStatus status,
        HubSummary hub,
        Double batteryPercent,
        Double latitude,
        Double longitude,
        String gpsHubId,
        Boolean moving,
        Boolean locked,
        String lastFaultType,
        String lastFaultSeverity,
        TelemetryEventType lastEventType,
        Instant lastSeenAt) {

    public static LiveVehicleResponse from(Vehicle vehicle) {
        return new LiveVehicleResponse(
                vehicle.getId(),
                vehicle.getUniqueSerial(),
                vehicle.getStatus(),
                vehicle.getHub() == null
                        ? null
                        : new HubSummary(vehicle.getHub().getId(), vehicle.getHub().getName()),
                vehicle.getBatteryPercent(),
                vehicle.getGpsLatitude(),
                vehicle.getGpsLongitude(),
                vehicle.getGpsHubId(),
                vehicle.getGpsMoving(),
                vehicle.getLocked(),
                vehicle.getLastFaultType(),
                vehicle.getLastFaultSeverity(),
                vehicle.getLastEventType(),
                vehicle.getLastSeenAt());
    }

    public record HubSummary(Long id, String name) {
    }
}
