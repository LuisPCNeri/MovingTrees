package pt.ua.MovingTree.exceptions;

public class InvalidVehicleAssignmentException extends RuntimeException {
    private final String field;

    public InvalidVehicleAssignmentException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
