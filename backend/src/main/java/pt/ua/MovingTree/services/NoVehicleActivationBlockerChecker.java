package pt.ua.MovingTree.services;

import java.util.Set;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.entities.Vehicle;

@Component
public class NoVehicleActivationBlockerChecker implements VehicleActivationBlockerChecker {
    @Override
    public Set<VehicleActivationBlocker> findBlockers(Vehicle vehicle) {
        return Set.of();
    }
}
