package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.VehicleType;

public record VehicleTypeResponse(
        Long id,
        String name,
        Integer batteryCapacity,
        Integer maxLoad,
        Integer autonomy,
        Long municipalityId) {
    public static VehicleTypeResponse from(VehicleType vehicleType) {
        return new VehicleTypeResponse(
                vehicleType.getId(),
                vehicleType.getName(),
                vehicleType.getBatteryCapacity(),
                vehicleType.getMaxLoad(),
                vehicleType.getAutonomy(),
                vehicleType.getMunicipality().getId());
    }
}
