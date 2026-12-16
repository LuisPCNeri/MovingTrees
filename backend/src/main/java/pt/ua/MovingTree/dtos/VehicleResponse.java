package pt.ua.MovingTree.dtos;

import java.util.Collection;
import java.util.List;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.VehicleStatus;

public record VehicleResponse(
        Long id,
        String uniqueSerial,
        VehicleStatus status,
        boolean active,
        HubSummary hub,
        TypeSummary type,
        MunicipalitySummary municipality,
        List<VehicleActivationBlocker> unavailableReasons) {
    /** {@code unavailableReasons} are the vehicle's current availability blockers; empty means it can be booked. */
    public static VehicleResponse from(Vehicle vehicle, Collection<VehicleActivationBlocker> unavailableReasons) {
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getUniqueSerial(),
                vehicle.getStatus(),
                vehicle.isActive(),
                vehicle.getHub() == null
                        ? null
                        : new HubSummary(vehicle.getHub().getId(), vehicle.getHub().getName()),
                new TypeSummary(
                        vehicle.getVehicleType().getId(),
                        vehicle.getVehicleType().getName(),
                        vehicle.getVehicleType().getBatteryCapacity(),
                        vehicle.getVehicleType().getMaxLoad(),
                        vehicle.getVehicleType().getAutonomy()),
                new MunicipalitySummary(vehicle.getMunicipality().getId(), vehicle.getMunicipality().getName()),
                unavailableReasons.stream().sorted().toList());
    }

    public record HubSummary(Long id, String name) {
    }

    public record TypeSummary(Long id, String name, Integer batteryCapacity, Integer maxLoad, Integer autonomy) {
    }

    public record MunicipalitySummary(Long id, String name) {
    }
}
