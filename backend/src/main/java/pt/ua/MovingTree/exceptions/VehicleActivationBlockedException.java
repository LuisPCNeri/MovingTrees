package pt.ua.MovingTree.exceptions;

import java.util.Comparator;
import java.util.Set;
import java.util.stream.Collectors;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;

public class VehicleActivationBlockedException extends RuntimeException {
    private final Set<VehicleActivationBlocker> blockers;

    public VehicleActivationBlockedException(Long vehicleId, Set<VehicleActivationBlocker> blockers) {
        super("Vehicle cannot be activated: " + blockers.stream()
                .sorted(Comparator.comparingInt(VehicleActivationBlocker::ordinal))
                .map(VehicleActivationBlocker::description)
                .collect(Collectors.joining(", "))
                + " (vehicle " + vehicleId + ")");
        this.blockers = Set.copyOf(blockers);
    }

    public Set<VehicleActivationBlocker> getBlockers() {
        return blockers;
    }
}
