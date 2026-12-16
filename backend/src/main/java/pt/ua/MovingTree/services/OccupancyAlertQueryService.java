package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.OccupancyAlertResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.OccupancyAlertRepository;
import pt.ua.MovingTree.repositories.OccupancyAlertSpecifications;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class OccupancyAlertQueryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final OccupancyAlertRepository occupancyAlertRepository;
    private final HubRepository hubRepository;
    private final CallerGuard callerGuard;

    public OccupancyAlertQueryService(
            OccupancyAlertRepository occupancyAlertRepository,
            HubRepository hubRepository,
            CallerGuard callerGuard) {
        this.occupancyAlertRepository = occupancyAlertRepository;
        this.hubRepository = hubRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<OccupancyAlertResponse> list(
            Long hubId, OccupancyLimitType limitType, Boolean active, int page, int size) {
        Paging.validate(page, size);
        Long municipalityId = callerGuard.requireFleetOperator();
        if (hubId != null && !hubRepository.existsByIdAndMunicipality_Id(hubId, municipalityId)) {
            throw new InvalidVehicleAssignmentException(
                    "hubId", "Hub does not exist in the operator's municipality");
        }
        Sort sort = Sort.by("raisedAt").descending().and(Sort.by("id").descending());
        Page<OccupancyAlertResponse> alerts = occupancyAlertRepository
                .findAll(
                        OccupancyAlertSpecifications.forListing(
                                municipalityId, hubId, limitType, active),
                        PageRequest.of(page, size, sort))
                .map(OccupancyAlertResponse::from);
        return PagedResponse.from(alerts);
    }
}
