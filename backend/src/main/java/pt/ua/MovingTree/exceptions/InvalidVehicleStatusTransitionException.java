package pt.ua.MovingTree.exceptions;

import pt.ua.MovingTree.enums.VehicleStatus;

public class InvalidVehicleStatusTransitionException extends RuntimeException {
    private final VehicleStatus fromStatus;
    private final VehicleStatus toStatus;

    public InvalidVehicleStatusTransitionException(VehicleStatus fromStatus, VehicleStatus toStatus) {
        super("Invalid vehicle status transition: " + fromStatus + " -> " + toStatus);
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
    }

    public VehicleStatus getFromStatus() {
        return fromStatus;
    }

    public VehicleStatus getToStatus() {
        return toStatus;
    }
}
