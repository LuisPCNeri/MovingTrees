package pt.ua.MovingTree.services;

import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.BookableVehicleResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.HubNotFoundException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.BookableVehicleFilter;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class HubBookableVehiclesService {
    private final CallerGuard callerGuard;
    private final AppUserRepository userRepository;
    private final HubRepository hubRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final VehicleRepository vehicleRepository;
    private final TeamVehicleTypeRestrictionRepository restrictionRepository;

    public HubBookableVehiclesService(
            CallerGuard callerGuard,
            AppUserRepository userRepository,
            HubRepository hubRepository,
            VehicleTypeRepository vehicleTypeRepository,
            VehicleRepository vehicleRepository,
            TeamVehicleTypeRestrictionRepository restrictionRepository) {
        this.callerGuard = callerGuard;
        this.userRepository = userRepository;
        this.hubRepository = hubRepository;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.vehicleRepository = vehicleRepository;
        this.restrictionRepository = restrictionRepository;
    }

    public List<BookableVehicleResponse> browseAvailableVehicles(
            Long hubId, Long typeId, Integer minLoad, Integer minAutonomy) {
        Long municipalityId = callerGuard.requireFieldWorkerAccess();
        Long userId = callerGuard.requireCallerUserId();
        AppUser user = userRepository.findByMunicipality_IdAndId(municipalityId, userId)
                .orElseThrow(() -> new ForbiddenOperationException("Caller is not a municipality user"));
        if (user.getRole() != AppUserRole.FIELD_WORKER || user.getStatus() != AppUserStatus.ACTIVE) {
            throw new ForbiddenOperationException("Only active field workers can browse available vehicles");
        }

        Hub hub = hubRepository.findByIdAndMunicipality_Id(hubId, municipalityId)
                .orElseThrow(() -> new HubNotFoundException(hubId));

        if (typeId != null && (typeId <= 0 || !vehicleTypeRepository.existsByIdAndMunicipality_Id(typeId, municipalityId))) {
            throw new InvalidVehicleAssignmentException(
                    "typeId", "Vehicle type does not exist in the caller's municipality");
        }
        if (minLoad != null && minLoad < 0) {
            throw new InvalidVehicleAssignmentException("minLoad", "minLoad must be non-negative");
        }
        if (minAutonomy != null && minAutonomy < 0) {
            throw new InvalidVehicleAssignmentException("minAutonomy", "minAutonomy must be non-negative");
        }

        Set<Long> restrictedTypeIds = restrictionRepository
                .findRestrictedVehicleTypeIds(municipalityId, user.getTeam().getId());
        if (typeId != null && restrictedTypeIds.contains(typeId)) {
            return List.of();
        }

        int minBatteryPercent = hub.getMunicipality().getMinReservationBatteryPercent();
        BookableVehicleFilter filter = new BookableVehicleFilter(
                municipalityId, hubId, typeId, minLoad, minAutonomy, (double) minBatteryPercent);

        return vehicleRepository.findBookable(filter)
                .stream()
                .filter(vehicle -> isBookableForWorker(vehicle, minBatteryPercent, restrictedTypeIds))
                .map(BookableVehicleResponse::from)
                .toList();
    }

    private boolean isBookableForWorker(
            Vehicle vehicle, int minBatteryPercent, Set<Long> restrictedTypeIds) {
        return !vehicle.isDeleted()
                && vehicle.isActive()
                && vehicle.getStatus() == VehicleStatus.AVAILABLE
                && !vehicle.isPendingMaintenance()
                && vehicle.getLastFaultType() == null
                && vehicle.getBatteryPercent() != null
                && vehicle.getBatteryPercent() >= minBatteryPercent
                && !restrictedTypeIds.contains(vehicle.getVehicleType().getId());
    }
}
