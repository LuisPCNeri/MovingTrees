package pt.ua.MovingTree.dtos;

import java.util.List;
import pt.ua.MovingTree.entities.Hub;

public record HubDetailsResponse(
        Long id,
        String name,
        double latitude,
        double longitude,
        boolean greenSpace,
        String municipality,
        long occupancy,
        List<VehicleResponse> vehicles) {
    public static HubDetailsResponse from(Hub hub, long occupancy, List<VehicleResponse> vehicles) {
        return new HubDetailsResponse(
                hub.getId(),
                hub.getName(),
                hub.getLatitude(),
                hub.getLongitude(),
                hub.isGreenSpace(),
                hub.getMunicipality().getName(),
                occupancy,
                vehicles);
    }
}
