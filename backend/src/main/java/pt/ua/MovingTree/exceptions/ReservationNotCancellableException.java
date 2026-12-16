package pt.ua.MovingTree.exceptions;

public class ReservationNotCancellableException extends RuntimeException {
    public ReservationNotCancellableException(String message) {
        super(message);
    }
}
