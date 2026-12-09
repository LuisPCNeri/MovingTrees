package pt.ua.MovingTree.exceptions;

public class TicketPhotoStorageException extends RuntimeException {
    public TicketPhotoStorageException(Throwable cause) {
        super("Photo upload failed", cause);
    }
}
