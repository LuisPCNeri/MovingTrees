package pt.ua.MovingTree.services;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.CreateHubRequest;
import pt.ua.MovingTree.dtos.HubResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.exceptions.DuplicateHubNameException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class HubService {
    private final HubRepository hubRepository;
    private final MunicipalityRepository municipalityRepository;
    private final CallerGuard callerGuard;

    public HubService(
            HubRepository hubRepository,
            MunicipalityRepository municipalityRepository,
            CallerGuard callerGuard) {
        this.hubRepository = hubRepository;
        this.municipalityRepository = municipalityRepository;
        this.callerGuard = callerGuard;
    }

    public HubResponse register(CreateHubRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        if (hubRepository.existsByNameAndMunicipality_Id(request.name(), municipalityId)) {
            throw new DuplicateHubNameException(request.name());
        }
        Municipality municipality = municipalityRepository.getReferenceById(municipalityId);
        Hub hub = new Hub(
                municipality, request.name(), request.latitude(), request.longitude(), request.greenSpace());
        Hub saved = hubRepository.save(hub);
        return HubResponse.from(saved, hubRepository.countVehiclesByHubId(saved.getId()));
    }

    @Transactional(readOnly = true)
    public List<HubResponse> list() {
        Long municipalityId = callerGuard.requireFleetOperator();
        return hubRepository.findAllWithOccupancyByMunicipalityId(municipalityId).stream()
                .map(HubResponse::from)
                .toList();
    }
}
