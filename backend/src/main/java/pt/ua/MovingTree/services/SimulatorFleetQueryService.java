package pt.ua.MovingTree.services;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.SimulatorFleetResponse;
import pt.ua.MovingTree.dtos.SimulatorHubResponse;
import pt.ua.MovingTree.dtos.SimulatorVehicleResponse;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;

@Service
@Transactional(readOnly = true)
public class SimulatorFleetQueryService {
    private final VehicleRepository vehicleRepository;
    private final HubRepository hubRepository;

    public SimulatorFleetQueryService(
            VehicleRepository vehicleRepository,
            HubRepository hubRepository) {
        this.vehicleRepository = vehicleRepository;
        this.hubRepository = hubRepository;
    }

    public SimulatorFleetResponse snapshot() {
        List<SimulatorVehicleResponse> vehicles = vehicleRepository.findAllByOrderByUniqueSerialAsc()
                .stream()
                .map(SimulatorVehicleResponse::from)
                .toList();
        List<SimulatorHubResponse> hubs = hubRepository.findAllByOrderByMunicipality_NameAscNameAsc()
                .stream()
                .map(SimulatorHubResponse::from)
                .toList();
        return new SimulatorFleetResponse(vehicles, hubs);
    }
}
