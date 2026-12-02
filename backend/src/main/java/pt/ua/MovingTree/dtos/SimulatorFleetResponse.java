package pt.ua.MovingTree.dtos;

import java.util.List;

public record SimulatorFleetResponse(
        List<SimulatorVehicleResponse> vehicles,
        List<SimulatorHubResponse> hubs) {
}
