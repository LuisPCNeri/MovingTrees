package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.VehicleStatusHistoryResponse;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleStatusEventRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class VehicleStatusHistoryService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final VehicleRepository vehicleRepository;
    private final VehicleStatusEventRepository statusEventRepository;
    private final CallerGuard callerGuard;

    public VehicleStatusHistoryService(
            VehicleRepository vehicleRepository,
            VehicleStatusEventRepository statusEventRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.statusEventRepository = statusEventRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<VehicleStatusHistoryResponse> list(Long vehicleId, int page, int size) {
        Paging.validate(page, size);
        Long municipalityId = callerGuard.requireFleetOperator();
        if (!vehicleRepository.existsByIdAndMunicipality_Id(vehicleId, municipalityId)) {
            throw new VehicleNotFoundException(vehicleId);
        }
        Page<VehicleStatusHistoryResponse> history = statusEventRepository
                .findByVehicle_IdOrderByOccurredAtAscIdAsc(vehicleId, PageRequest.of(page, size))
                .map(VehicleStatusHistoryResponse::from);
        return PagedResponse.from(history);
    }
}
