package pt.ua.MovingTree.exceptions;

public class VehicleTypeInUseException extends RuntimeException {
    public VehicleTypeInUseException() {
        super("Vehicle type is in use and cannot be deleted");
    }
}
