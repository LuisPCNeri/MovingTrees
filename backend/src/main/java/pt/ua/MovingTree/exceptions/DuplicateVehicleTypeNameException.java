package pt.ua.MovingTree.exceptions;

public class DuplicateVehicleTypeNameException extends RuntimeException {
    public DuplicateVehicleTypeNameException(String name) {
        super("Vehicle type name already exists: " + name);
    }
}
