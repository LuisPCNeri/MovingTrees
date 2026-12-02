package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.Vehicle;

public record SimulatorVehicleResponse(
        String serial,
        String municipality,
        String hub,
        int batteryCapacityWh) {
    public static SimulatorVehicleResponse from(Vehicle vehicle) {
        return new SimulatorVehicleResponse(
                vehicle.getSerial(),
                vehicle.getMunicipality().getName(),
                vehicle.getHub().getCode(),
                vehicle.getBatteryCapacityWh());
    }
}
