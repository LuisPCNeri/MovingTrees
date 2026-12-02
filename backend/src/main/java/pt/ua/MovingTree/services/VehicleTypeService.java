package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import pt.ua.MovingTree.dtos.CreateVehicleTypeRequest;
import pt.ua.MovingTree.dtos.VehicleTypeResponse;
import pt.ua.MovingTree.exceptions.DuplicateVehicleTypeNameException;
import pt.ua.MovingTree.exceptions.VehicleTypeInUseException;
import pt.ua.MovingTree.exceptions.VehicleTypeNotFoundException;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.repositories.MunicipalityRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class VehicleTypeService {
    private final VehicleTypeRepository vehicleTypeRepository;
    private final MunicipalityRepository municipalityRepository;
    private final VehicleRepository vehicleRepository;
    private final CallerGuard callerGuard;

    public VehicleTypeService(
            VehicleTypeRepository vehicleTypeRepository,
            MunicipalityRepository municipalityRepository,
            VehicleRepository vehicleRepository,
            CallerGuard callerGuard) {
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.municipalityRepository = municipalityRepository;
        this.vehicleRepository = vehicleRepository;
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
        Long municipalityId = callerGuard.requireFleetOperator();
        return vehicleTypeRepository.findAllByMunicipality_IdOrderByNameAsc(municipalityId).stream()
                .map(VehicleTypeResponse::from)
                .toList();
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
            throw new VehicleTypeInUseException(id);
        }
        vehicleTypeRepository.delete(vehicleType);
    }
}
