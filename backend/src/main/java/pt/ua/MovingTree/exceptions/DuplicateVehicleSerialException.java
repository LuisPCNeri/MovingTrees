package pt.ua.MovingTree.exceptions;

public class DuplicateVehicleSerialException extends RuntimeException {
    public DuplicateVehicleSerialException(String serial) {
        super("Vehicle serial already exists: " + serial);
    }
}
