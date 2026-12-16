package pt.ua.MovingTree.exceptions;

public class TicketPhotoTooLargeException extends RuntimeException {
    public TicketPhotoTooLargeException() {
        super("Photo must not exceed 5 MiB");
    }
}
