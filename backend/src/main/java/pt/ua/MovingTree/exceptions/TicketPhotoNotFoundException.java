package pt.ua.MovingTree.exceptions;

public class TicketPhotoNotFoundException extends RuntimeException {
    public TicketPhotoNotFoundException(Long ticketId) {
        super("Photo not found for ticket " + ticketId);
    }
}
