package pt.ua.MovingTree.exceptions;

public class VehicleTypeNotFoundException extends RuntimeException {
    public VehicleTypeNotFoundException(Long id) {
        super("Vehicle type not found: " + id);
    }
}
