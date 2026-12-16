package pt.ua.MovingTree.services;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.VehicleAvailabilityLogResponse;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.repositories.AvailabilityEventRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class VehicleAvailabilityLogService {
    public static final int MAX_PAGE_SIZE = Paging.MAX_PAGE_SIZE;

    private final VehicleRepository vehicleRepository;
    private final AvailabilityEventRepository availabilityEventRepository;
    private final CallerGuard callerGuard;

    public VehicleAvailabilityLogService(
            VehicleRepository vehicleRepository,
            AvailabilityEventRepository availabilityEventRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.availabilityEventRepository = availabilityEventRepository;
        this.callerGuard = callerGuard;
    }

    public PagedResponse<VehicleAvailabilityLogResponse> list(Long vehicleId, int page, int size) {
        Paging.validate(page, size);
        Long municipalityId = callerGuard.requireFleetOperator();
        if (!vehicleRepository.existsByIdAndMunicipality_Id(vehicleId, municipalityId)) {
            throw new VehicleNotFoundException(vehicleId);
        }
        Page<VehicleAvailabilityLogResponse> log = availabilityEventRepository
                .findByVehicle_IdOrderByOccurredAtAscIdAsc(vehicleId, PageRequest.of(page, size))
                .map(VehicleAvailabilityLogResponse::from);
        return PagedResponse.from(log);
    }
}
