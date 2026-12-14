package pt.ua.MovingTree.domain;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.exceptions.InvalidVehicleStatusTransitionException;

public final class VehicleStatusTransitions {
    private static final Map<VehicleStatus, Set<VehicleStatus>> ALLOWED = Map.of(
            VehicleStatus.AVAILABLE,
            EnumSet.of(VehicleStatus.RESERVED, VehicleStatus.MAINTENANCE, VehicleStatus.OUT_OF_SERVICE),
            VehicleStatus.RESERVED,
            EnumSet.of(VehicleStatus.IN_USE, VehicleStatus.AVAILABLE),
            VehicleStatus.IN_USE,
            EnumSet.of(VehicleStatus.AVAILABLE, VehicleStatus.MAINTENANCE),
            VehicleStatus.MAINTENANCE,
            EnumSet.of(VehicleStatus.OUT_OF_SERVICE),
            VehicleStatus.OUT_OF_SERVICE,
            EnumSet.noneOf(VehicleStatus.class));

    private VehicleStatusTransitions() {
    }

    public static boolean isAllowed(VehicleStatus from, VehicleStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void validate(VehicleStatus from, VehicleStatus to) {
        if (!isAllowed(from, to)) {
            throw new InvalidVehicleStatusTransitionException(from, to);
        }
    }
}
