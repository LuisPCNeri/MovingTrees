package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.MaintenanceInterventionResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.MaintenanceTicketInterventionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class VehicleMaintenanceHistoryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final VehicleRepository vehicleRepository;
    private final MaintenanceTicketInterventionRepository interventionRepository;
    private final CallerGuard callerGuard;

    public VehicleMaintenanceHistoryService(
            VehicleRepository vehicleRepository,
            MaintenanceTicketInterventionRepository interventionRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.interventionRepository = interventionRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<MaintenanceInterventionResponse> list(Long vehicleId, int page, int size) {
        Paging.validate(page, size);
        Long municipalityId = callerGuard.requireFleetOperator();
        if (!vehicleRepository.existsByIdAndMunicipality_Id(vehicleId, municipalityId)) {
            throw new VehicleNotFoundException(vehicleId);
        }
        Page<MaintenanceInterventionResponse> history = interventionRepository
                .findByVehicle_IdOrderByPerformedAtAscIdAsc(vehicleId, PageRequest.of(page, size))
                .map(MaintenanceInterventionResponse::from);
        return PagedResponse.from(history);
    }
}
