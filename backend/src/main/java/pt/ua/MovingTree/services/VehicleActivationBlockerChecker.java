package pt.ua.MovingTree.services;

import java.util.Set;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.entities.Vehicle;

public interface VehicleActivationBlockerChecker {
    Set<VehicleActivationBlocker> findBlockers(Vehicle vehicle);
}
