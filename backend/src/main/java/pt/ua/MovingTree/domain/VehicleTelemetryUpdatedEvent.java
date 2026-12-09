package pt.ua.MovingTree.domain;

import pt.ua.MovingTree.dtos.LiveVehicleResponse;

public record VehicleTelemetryUpdatedEvent(Long municipalityId, LiveVehicleResponse vehicle) {
}
