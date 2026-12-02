package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.Hub;

public record SimulatorHubResponse(
        String municipality,
        String hub,
        double latitude,
        double longitude) {
    public static SimulatorHubResponse from(Hub hub) {
        return new SimulatorHubResponse(
                hub.getMunicipality().getName(),
                hub.getCode(),
                hub.getLatitude(),
                hub.getLongitude());
    }
}
