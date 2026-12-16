package pt.ua.MovingTree.exceptions;

public class VehicleInUseException extends RuntimeException {
    public VehicleInUseException(Long id) {
        super("Vehicle cannot be edited while reserved or in use: " + id);
    }
}
