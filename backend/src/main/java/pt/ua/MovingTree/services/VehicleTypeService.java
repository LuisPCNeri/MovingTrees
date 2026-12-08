package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Set;
import pt.ua.MovingTree.dtos.CreateVehicleTypeRequest;
import pt.ua.MovingTree.dtos.VehicleTypeResponse;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.DuplicateVehicleTypeNameException;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.VehicleTypeInUseException;
import pt.ua.MovingTree.exceptions.VehicleTypeNotFoundException;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.TeamVehicleTypeRestrictionRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class VehicleTypeService {
    private final VehicleTypeRepository vehicleTypeRepository;
    private final MunicipalityRepository municipalityRepository;
    private final VehicleRepository vehicleRepository;
    private final AppUserRepository userRepository;
    private final TeamVehicleTypeRestrictionRepository restrictionRepository;
    private final CallerGuard callerGuard;

    public VehicleTypeService(
            VehicleTypeRepository vehicleTypeRepository,
            MunicipalityRepository municipalityRepository,
            VehicleRepository vehicleRepository,
            AppUserRepository userRepository,
            TeamVehicleTypeRestrictionRepository restrictionRepository,
            CallerGuard callerGuard) {
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.municipalityRepository = municipalityRepository;
        this.vehicleRepository = vehicleRepository;
        this.userRepository = userRepository;
        this.restrictionRepository = restrictionRepository;
        this.callerGuard = callerGuard;
    }

    public VehicleTypeResponse create(CreateVehicleTypeRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        if (vehicleTypeRepository.existsByName(request.name())) {
            throw new DuplicateVehicleTypeNameException(request.name());
        }
        Municipality municipality = municipalityRepository.getReferenceById(municipalityId);
        VehicleType vehicleType = new VehicleType(
                request.name(), request.batteryCapacity(), request.maxLoad(), request.autonomy(), municipality);
        return VehicleTypeResponse.from(vehicleTypeRepository.save(vehicleType));
    }

    @Transactional(readOnly = true)
    public List<VehicleTypeResponse> list() {
        CallerGuard.CallerIdentity caller = callerGuard.requireFleetOperatorOrFieldWorker();
        List<VehicleType> types = vehicleTypeRepository
                .findAllByMunicipality_IdOrderByNameAsc(caller.municipalityId());
        if (caller.role() == AppUserRole.FIELD_WORKER) {
            AppUser user = userRepository.findByMunicipality_IdAndId(caller.municipalityId(), caller.userId())
                    .orElseThrow(() -> new ForbiddenOperationException("Caller is not a municipality user"));
            if (user.getRole() != AppUserRole.FIELD_WORKER || user.getStatus() != AppUserStatus.ACTIVE) {
                throw new ForbiddenOperationException("Only active field workers can access vehicle types");
            }
            Set<Long> restrictedTypeIds = restrictionRepository
                    .findRestrictedVehicleTypeIds(caller.municipalityId(), user.getTeam().getId());
            types = types.stream()
                    .filter(type -> !restrictedTypeIds.contains(type.getId()))
                    .toList();
        }
        return types.stream().map(VehicleTypeResponse::from).toList();
    }

    public VehicleTypeResponse update(Long id, CreateVehicleTypeRequest request) {
        Long municipalityId = callerGuard.requireFleetOperator();
        VehicleType vehicleType = vehicleTypeRepository.findByIdAndMunicipality_Id(id, municipalityId)
                .orElseThrow(() -> new VehicleTypeNotFoundException(id));
        if (vehicleTypeRepository.existsByNameAndIdNot(request.name(), id)) {
            throw new DuplicateVehicleTypeNameException(request.name());
        }
        vehicleType.updateCharacteristics(
                request.name(), request.batteryCapacity(), request.maxLoad(), request.autonomy());
        return VehicleTypeResponse.from(vehicleTypeRepository.save(vehicleType));
    }

    public void delete(Long id) {
        Long municipalityId = callerGuard.requireFleetOperator();
        VehicleType vehicleType = vehicleTypeRepository.findByIdAndMunicipality_Id(id, municipalityId)
                .orElseThrow(() -> new VehicleTypeNotFoundException(id));
        if (vehicleRepository.existsByVehicleType_Id(id)) {
            throw new VehicleTypeInUseException();
        }
        vehicleTypeRepository.delete(vehicleType);
    }
}
