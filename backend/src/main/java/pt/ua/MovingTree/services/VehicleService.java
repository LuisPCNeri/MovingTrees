package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.CreateVehicleRequest;
import pt.ua.MovingTree.dtos.VehicleResponse;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleType;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.DuplicateVehicleSerialException;
import pt.ua.MovingTree.exceptions.InvalidVehicleAssignmentException;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleTypeRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class VehicleService {
    private final VehicleRepository vehicleRepository;
    private final VehicleTypeRepository vehicleTypeRepository;
    private final HubRepository hubRepository;
    private final CallerGuard callerGuard;

    public VehicleService(
            VehicleRepository vehicleRepository,
            VehicleTypeRepository vehicleTypeRepository,
            HubRepository hubRepository,
            CallerGuard callerGuard) {
        this.vehicleRepository = vehicleRepository;
        this.vehicleTypeRepository = vehicleTypeRepository;
        this.hubRepository = hubRepository;
        this.callerGuard = callerGuard;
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
        return VehicleResponse.from(vehicleRepository.save(vehicle));
    }
}
