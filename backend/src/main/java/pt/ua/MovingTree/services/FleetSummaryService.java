package pt.ua.MovingTree.services;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.FleetStatusCountResponse;
import pt.ua.MovingTree.dtos.FleetSummaryResponse;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleStatusCount;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class FleetSummaryService {
    private final VehicleRepository vehicleRepository;
    private final HubRepository hubRepository;
    private final CallerGuard callerGuard;

    public FleetSummaryService(
            VehicleRepository vehicleRepository,
            HubRepository hubRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.hubRepository = hubRepository;
        this.callerGuard = callerGuard;
    }

    public FleetSummaryResponse summary(Long hubId, VehicleStatus status, Boolean active) {
        Long municipalityId = callerGuard.requireFleetOperator();
        if (hubId != null && !hubRepository.existsByIdAndMunicipality_Id(hubId, municipalityId)) {
            throw new InvalidVehicleAssignmentException(
                    "hubId", "Hub does not exist in the operator's municipality");
        }

        Map<VehicleStatus, Long> counts = new EnumMap<>(VehicleStatus.class);
        for (VehicleStatus vehicleStatus : VehicleStatus.values()) {
            counts.put(vehicleStatus, 0L);
        }
        for (VehicleStatusCount row : vehicleRepository.countByStatus(municipalityId, hubId, active)) {
            if (status == null || row.status() == status) {
                counts.put(row.status(), row.total());
            }
        }

        return new FleetSummaryResponse(Arrays.stream(VehicleStatus.values())
                .map(vehicleStatus -> new FleetStatusCountResponse(vehicleStatus, counts.get(vehicleStatus)))
                .toList());
    }
}
