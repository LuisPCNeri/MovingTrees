package pt.ua.MovingTree.exceptions;

public class VehicleTypeInUseException extends RuntimeException {
    public VehicleTypeInUseException(Long id) {
        super("Vehicle type is in use: " + id);
    }
}
