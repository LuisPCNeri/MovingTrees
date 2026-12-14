package pt.ua.MovingTree.exceptions;

public class MunicipalityFilterException extends RuntimeException {
    public MunicipalityFilterException(String message) {
        super(message);
    }

    public MunicipalityFilterException(String message, Throwable cause) {
        super(message, cause);
    }
}
