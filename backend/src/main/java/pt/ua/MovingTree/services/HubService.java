package pt.ua.MovingTree.services;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.CreateHubRequest;
import pt.ua.MovingTree.dtos.HubDetailsResponse;
import pt.ua.MovingTree.dtos.HubOccupancyOverviewResponse;
import pt.ua.MovingTree.dtos.HubResponse;
import pt.ua.MovingTree.dtos.VehicleResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.exceptions.DuplicateHubNameException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class HubService {
    private final HubRepository hubRepository;
    private final MunicipalityRepository municipalityRepository;
    private final VehicleRepository vehicleRepository;
    private final OccupancyAlertRepository occupancyAlertRepository;
    private final CallerGuard callerGuard;
    private final MunicipalRulesService municipalRulesService;
    private final AvailabilityRecomputationService availabilityService;

    public HubService(
            HubRepository hubRepository,
            MunicipalityRepository municipalityRepository,
            VehicleRepository vehicleRepository,
            OccupancyAlertRepository occupancyAlertRepository,
            CallerGuard callerGuard,
            MunicipalRulesService municipalRulesService,
            AvailabilityRecomputationService availabilityService) {
        this.hubRepository = hubRepository;
        this.municipalityRepository = municipalityRepository;
        this.vehicleRepository = vehicleRepository;
        this.occupancyAlertRepository = occupancyAlertRepository;
        this.callerGuard = callerGuard;
        this.municipalRulesService = municipalRulesService;
        this.availabilityService = availabilityService;
    }

    public HubResponse register(CreateHubRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        if (hubRepository.existsByNameAndMunicipality_Id(request.name(), municipalityId)) {
            throw new DuplicateHubNameException(request.name());
        }
        Municipality municipality = municipalityRepository.getReferenceById(municipalityId);
        Hub hub = new Hub(
                municipality, request.name(), request.latitude(), request.longitude(), request.greenSpace());
        var rules = municipalRulesService.currentNow(municipalityId);
        hub.updateOccupancyLimits(rules.getHubMinimumOccupancy(), rules.getHubMaximumOccupancy());
        Hub saved = hubRepository.save(hub);
        return HubResponse.from(saved, hubRepository.countVehiclesByHubId(saved.getId()));
    }

    @Transactional(readOnly = true)
    public List<HubResponse> list() {
        Long municipalityId = callerGuard.requireFleetOperatorOrFieldWorker().municipalityId();
        return hubRepository.findAllWithOccupancyByMunicipalityId(municipalityId).stream()
                .map(HubResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<HubOccupancyOverviewResponse> overview() {
        Long municipalityId = callerGuard.requireFleetOperator();
        Map<Long, OccupancyAlert> activeAlerts = occupancyAlertRepository
                .findByHub_Municipality_IdAndClearedAtIsNull(municipalityId)
                .stream()
                .collect(Collectors.toMap(
                        alert -> alert.getHub().getId(), Function.identity(), (first, ignored) -> first));
        return hubRepository.findOccupancyOverviewByMunicipalityId(municipalityId).stream()
                .map(row -> HubOccupancyOverviewResponse.from(row, activeAlerts.get(row.id())))
                .toList();
    }

    @Transactional(readOnly = true)
    public HubDetailsResponse getById(Long id) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Hub hub = hubRepository.findByIdAndMunicipality_Id(id, municipalityId)
                .orElseThrow(() -> new HubNotFoundException(id));
        List<VehicleResponse> vehicles = vehicleRepository
                .findAllByHub_IdAndMunicipality_IdAndDeletedFalseOrderByIdAsc(id, municipalityId)
                .stream()
                .map(vehicle -> VehicleResponse.from(vehicle, availabilityService.findBlockers(vehicle)))
                .toList();
        return HubDetailsResponse.from(hub, hubRepository.countVehiclesByHubId(id), vehicles);
    }

    public HubResponse update(Long id, CreateHubRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Hub hub = hubRepository.findByIdAndMunicipality_Id(id, municipalityId)
                .orElseThrow(() -> new HubNotFoundException(id));
        if (hubRepository.existsByNameAndMunicipality_IdAndIdNot(request.name(), municipalityId, id)) {
            throw new DuplicateHubNameException(request.name());
        }
        hub.update(request.name(), request.latitude(), request.longitude(), request.greenSpace());
        Hub saved = hubRepository.save(hub);
        return HubResponse.from(saved, hubRepository.countVehiclesByHubId(id));
    }
}
