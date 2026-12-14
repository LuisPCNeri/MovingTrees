package pt.ua.MovingTree.services;

import java.util.Optional;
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

    public Optional<VehicleStatusEvent> restoreAvailability(Vehicle vehicle, String reason) {
        if (vehicle.getStatus() != VehicleStatus.MAINTENANCE) {
            return Optional.empty();
        }
        vehicle.changeStatus(VehicleStatus.AVAILABLE);
        vehicleRepository.save(vehicle);
        return Optional.of(statusEventRepository.save(
                new VehicleStatusEvent(vehicle, VehicleStatus.MAINTENANCE, VehicleStatus.AVAILABLE, reason)));
    }

    public VehicleStatusEvent recordInitialStatus(Vehicle vehicle, String reason) {
        return statusEventRepository.save(
                new VehicleStatusEvent(vehicle, null, vehicle.getStatus(), reason));
    }
}
