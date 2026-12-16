package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.VehicleStatus;

public record BookableVehicleResponse(
        Long id,
        String uniqueSerial,
        VehicleStatus status,
        boolean available,
        Double batteryPercent,
        HubSummary hub,
        TypeSummary type) {
    public static BookableVehicleResponse from(Vehicle vehicle) {
        return new BookableVehicleResponse(
                vehicle.getId(),
                vehicle.getUniqueSerial(),
                vehicle.getStatus(),
                vehicle.getStatus() == VehicleStatus.AVAILABLE,
                vehicle.getBatteryPercent(),
                vehicle.getHub() == null
                        ? null
                        : new HubSummary(vehicle.getHub().getId(), vehicle.getHub().getName()),
                new TypeSummary(
                        vehicle.getVehicleType().getId(),
                        vehicle.getVehicleType().getName(),
                        vehicle.getVehicleType().getBatteryCapacity(),
                        vehicle.getVehicleType().getMaxLoad(),
                        vehicle.getVehicleType().getAutonomy()));
    }

    public record HubSummary(Long id, String name) {
    }

    public record TypeSummary(Long id, String name, Integer batteryCapacity, Integer maxLoad, Integer autonomy) {
    }
}
