package pt.ua.MovingTree.exceptions;

public class ReservationConflictException extends RuntimeException {
    public ReservationConflictException() {
        super("Vehicle already has a reservation for the requested period");
    }
}
