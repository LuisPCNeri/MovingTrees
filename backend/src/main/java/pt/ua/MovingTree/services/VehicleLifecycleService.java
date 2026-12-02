package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.VehicleStatusTransitions;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.entities.VehicleStatusEvent;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.repositories.VehicleStatusEventRepository;

@Service
@Transactional
public class VehicleLifecycleService {
    private final VehicleRepository vehicleRepository;
    private final VehicleStatusEventRepository statusEventRepository;

    public VehicleLifecycleService(
            VehicleRepository vehicleRepository,
            VehicleStatusEventRepository statusEventRepository) {
        this.vehicleRepository = vehicleRepository;
        this.statusEventRepository = statusEventRepository;
    }

    public VehicleStatusEvent changeStatus(Vehicle vehicle, VehicleStatus target, String reason) {
        VehicleStatus from = vehicle.getStatus();
        VehicleStatusTransitions.validate(from, target);
        vehicle.changeStatus(target);
        vehicleRepository.save(vehicle);
        return statusEventRepository.save(new VehicleStatusEvent(vehicle, from, target, reason));
    }

    public VehicleStatusEvent recordInitialStatus(Vehicle vehicle, String reason) {
        return statusEventRepository.save(
                new VehicleStatusEvent(vehicle, null, vehicle.getStatus(), reason));
    }
}
