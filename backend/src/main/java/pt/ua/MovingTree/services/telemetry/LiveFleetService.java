package pt.ua.MovingTree.services.telemetry;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.LiveVehicleResponse;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class LiveFleetService {
    private final VehicleRepository vehicleRepository;
    private final CallerGuard callerGuard;

    public LiveFleetService(VehicleRepository vehicleRepository, CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.callerGuard = callerGuard;
    }

    public List<LiveVehicleResponse> liveFleet() {
        Long municipalityId = callerGuard.requireFleetOperator();
        return vehicleRepository
                .findAllByMunicipality_IdAndDeletedFalseOrderByUniqueSerialAsc(municipalityId)
                .stream()
                .map(LiveVehicleResponse::from)
                .toList();
    }
}
