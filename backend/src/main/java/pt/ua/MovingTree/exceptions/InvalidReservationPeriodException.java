package pt.ua.MovingTree.exceptions;

public class InvalidReservationPeriodException extends RuntimeException {
    public InvalidReservationPeriodException() {
        super("Reservation startAt must be before endAt");
    }

    public InvalidReservationPeriodException(String message) {
        super(message);
    }
}
