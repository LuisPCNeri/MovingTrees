package pt.ua.MovingTree.services;

import java.time.Clock;
import java.util.Objects;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.CreateVehicleRequest;
import pt.ua.MovingTree.dtos.TransferVehicleRequest;
import pt.ua.MovingTree.dtos.UpdateVehicleRequest;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.dtos.VehicleResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.DuplicateVehicleSerialException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.exceptions.VehicleActivationBlockedException;
import pt.ua.MovingTree.exceptions.VehicleNotFoundException;
import pt.ua.MovingTree.exceptions.VehicleInUseException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.SameHubTransferException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.ReservationRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleSpecifications;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class VehicleService {
    private final VehicleRepository vehicleRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final HubRepository hubRepository;
    private final ReservationRepository reservationRepository;
    private final CallerGuard callerGuard;
    private final VehicleLifecycleService vehicleLifecycleService;
    private final VehicleActivationBlockerChecker activationBlockerChecker;
    private final HubOccupancyMonitor hubOccupancyMonitor;
    private final AvailabilityRecomputationService availabilityService;
    private final Clock clock;

    public VehicleService(
            VehicleRepository vehicleRepository,
            VehicleTypeRepository vehicleTypeRepository,
            HubRepository hubRepository,
            ReservationRepository reservationRepository,
            CallerGuard callerGuard,
            VehicleLifecycleService vehicleLifecycleService,
            VehicleActivationBlockerChecker activationBlockerChecker,
            HubOccupancyMonitor hubOccupancyMonitor,
            AvailabilityRecomputationService availabilityService,
            Clock clock) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.hubRepository = hubRepository;
        this.reservationRepository = reservationRepository;
        this.callerGuard = callerGuard;
        this.vehicleLifecycleService = vehicleLifecycleService;
        this.activationBlockerChecker = activationBlockerChecker;
        this.hubOccupancyMonitor = hubOccupancyMonitor;
        this.availabilityService = availabilityService;
        this.clock = clock;
    }

    private VehicleResponse toResponse(Vehicle vehicle) {
        return VehicleResponse.from(vehicle, availabilityService.findBlockers(vehicle));
    }

    public VehicleResponse register(CreateVehicleRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        if (vehicleRepository.existsByUniqueSerial(request.uniqueSerial())) {
            throw new DuplicateVehicleSerialException(request.uniqueSerial());
        }
        VehicleType vehicleType = vehicleTypeRepository
                .findByIdAndMunicipality_Id(request.vehicleTypeId(), municipalityId)
                .orElseThrow(() -> new InvalidVehicleAssignmentException(
                        "vehicleTypeId", "Vehicle type must belong to the operator's municipality"));
        Hub hub = hubRepository.findByIdAndMunicipality_Id(request.hubId(), municipalityId)
                .orElseThrow(() -> new InvalidVehicleAssignmentException(
                        "hubId", "Hub must belong to the operator's municipality"));
        Vehicle vehicle = new Vehicle(
                request.uniqueSerial(), vehicleType, hub, VehicleStatus.AVAILABLE, hub.getMunicipality());
        Vehicle savedVehicle = vehicleRepository.save(vehicle);
        vehicleLifecycleService.recordInitialStatus(savedVehicle, "Vehicle registered");
        hubOccupancyMonitor.recalculate(hub);
        return toResponse(savedVehicle);
    }

    @Transactional(readOnly = true)
    public PagedResponse<VehicleResponse> list(VehicleStatus status, Long hubId, Long typeId, int page, int size) {
        Long municipalityId = callerGuard.requireFleetOperator();
        if (page < 0 || size < 1 || size > Paging.MAX_PAGE_SIZE) {
            throw new InvalidPagingException(
                    "Page must be non-negative and size must be between 1 and " + Paging.MAX_PAGE_SIZE);
        }
        if (hubId != null && !hubRepository.existsByIdAndMunicipality_Id(hubId, municipalityId)) {
            throw new InvalidVehicleAssignmentException("hubId", "Hub does not exist in the operator's municipality");
        }
        if (typeId != null && !vehicleTypeRepository.existsByIdAndMunicipality_Id(typeId, municipalityId)) {
            throw new InvalidVehicleAssignmentException(
                    "typeId", "Vehicle type does not exist in the operator's municipality");
        }

        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("id").ascending());
        Page<VehicleResponse> result = vehicleRepository.findAll(
                        VehicleSpecifications.inMunicipality(municipalityId, status, hubId, typeId), pageRequest)
                .map(this::toResponse);
        return PagedResponse.from(result);
    }

    @Transactional(readOnly = true)
    public VehicleResponse getById(Long id) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Vehicle vehicle = vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(id, municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
        return toResponse(vehicle);
    }

    public VehicleResponse update(Long id, UpdateVehicleRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Vehicle vehicle = vehicleRepository.findForFleetMutation(id, municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
        if (hasBlockingReservation(vehicle)) {
            throw new VehicleInUseException(id);
        }
        if (vehicleRepository.existsByUniqueSerialAndIdNot(request.uniqueSerial(), id)) {
            throw new DuplicateVehicleSerialException(request.uniqueSerial());
        }
        VehicleType vehicleType = vehicleTypeRepository
                .findByIdAndMunicipality_Id(request.vehicleTypeId(), municipalityId)
                .orElseThrow(() -> new InvalidVehicleAssignmentException(
                        "vehicleTypeId", "Vehicle type must belong to the operator's municipality"));
        Hub hub = hubRepository.findByIdAndMunicipality_Id(request.hubId(), municipalityId)
                .orElseThrow(() -> new InvalidVehicleAssignmentException(
                        "hubId", "Hub must belong to the operator's municipality"));
        Hub sourceHub = vehicle.getHub();
        vehicle.update(request.uniqueSerial(), vehicleType, hub);
        if (vehicle.getStatus() != request.status()) {
            vehicleLifecycleService.changeStatus(vehicle, request.status(), "Vehicle updated");
        } else {
            vehicleRepository.save(vehicle);
        }
        if (hubChanged(sourceHub, hub)) {
            vehicleRepository.flush();
            recalculateOccupancy(hub, sourceHub);
        }
        return toResponse(vehicle);
    }

    public VehicleResponse changeActivation(Long id, boolean active) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Vehicle vehicle = vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(id, municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
        if (vehicle.isActive() == active) {
            return toResponse(vehicle);
        }
        if (active) {
            var blockers = activationBlockerChecker.findBlockers(vehicle);
            if (!blockers.isEmpty()) {
                throw new VehicleActivationBlockedException(id, blockers);
            }
            vehicle.activate();
        } else {
            if (vehicle.getStatus() == VehicleStatus.IN_USE) {
                throw new VehicleInUseException(id);
            }
            vehicle.deactivate();
        }
        vehicleRepository.save(vehicle);
        return toResponse(vehicle);
    }

    public VehicleResponse transfer(Long id, TransferVehicleRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Vehicle vehicle = vehicleRepository.findForFleetMutation(id, municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
        if (hasBlockingReservation(vehicle)) {
            throw new VehicleInUseException(id);
        }
        Hub targetHub = hubRepository.findByIdAndMunicipality_Id(request.targetHubId(), municipalityId)
                .orElseThrow(() -> new HubNotFoundException(request.targetHubId()));
        Hub sourceHub = vehicle.getHub();
        if (sourceHub != null && sourceHub.getId().equals(targetHub.getId())) {
            throw new SameHubTransferException(targetHub.getId());
        }
        vehicle.transferTo(targetHub);
        Vehicle savedVehicle = vehicleRepository.saveAndFlush(vehicle);
        recalculateOccupancy(targetHub, sourceHub);
        return toResponse(savedVehicle);
    }

    public void delete(Long id) {
        Long municipalityId = callerGuard.requireFleetOperator();
        Vehicle vehicle = vehicleRepository.findForFleetMutation(id, municipalityId)
                .orElseThrow(() -> new VehicleNotFoundException(id));
        if (hasBlockingReservation(vehicle)) {
            throw new VehicleInUseException(id);
        }
        Hub hub = vehicle.getHub();
        vehicle.softDelete();
        vehicleRepository.saveAndFlush(vehicle);
        if (hub != null) {
            hubOccupancyMonitor.recalculate(hub);
        }
    }

    private boolean hasBlockingReservation(Vehicle vehicle) {
        return vehicle.getStatus() == VehicleStatus.RESERVED
                || vehicle.getStatus() == VehicleStatus.IN_USE
                || reservationRepository.existsCurrentOrFutureForVehicle(
                        vehicle.getId(), ReservationStatus.ACTIVE_STATUSES, clock.instant());
    }

    private boolean hubChanged(Hub sourceHub, Hub targetHub) {
        return sourceHub != targetHub
                && !Objects.equals(
                        sourceHub == null ? null : sourceHub.getId(),
                        targetHub == null ? null : targetHub.getId());
    }

    private void recalculateOccupancy(Hub targetHub, Hub sourceHub) {
        if (targetHub != null) {
            hubOccupancyMonitor.recalculate(targetHub);
        }
        if (sourceHub != null) {
            hubOccupancyMonitor.recalculate(sourceHub);
        }
    }
}
