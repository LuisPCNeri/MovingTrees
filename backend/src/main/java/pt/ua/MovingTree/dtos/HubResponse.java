package pt.ua.MovingTree.dtos;

import pt.ua.MovingTree.entities.Hub;

public record HubResponse(
        Long id,
        String name,
        double latitude,
        double longitude,
        boolean greenSpace,
        String municipality,
        long occupancy) {
    public static HubResponse from(Hub hub, long occupancy) {
        return new HubResponse(
                hub.getId(),
                hub.getName(),
                hub.getLatitude(),
                hub.getLongitude(),
                hub.isGreenSpace(),
                hub.getMunicipality().getName(),
                occupancy);
    }

    public static HubResponse from(HubOccupancyRow row) {
        return new HubResponse(
                row.id(),
                row.name(),
                row.latitude(),
                row.longitude(),
                row.greenSpace(),
                row.municipality(),
                row.occupancy());
    }
}
