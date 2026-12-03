package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.Vehicle;

public record SimulatorVehicleResponse(
        String serial,
        String municipality,
        String hub,
        int batteryCapacityWh) {
    public static SimulatorVehicleResponse from(Vehicle vehicle) {
        return new SimulatorVehicleResponse(
                vehicle.getUniqueSerial(),
                vehicle.getMunicipality().getName(),
                vehicle.getHub() == null ? null : vehicle.getHub().getName(),
                vehicle.getVehicleType().getBatteryCapacity());
    }
}
