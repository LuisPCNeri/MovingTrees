package pt.ua.MovingTree.exceptions;

public class NotificationNotFoundException extends RuntimeException {
    public NotificationNotFoundException(Long id) {
        super("Notification " + id + " was not found");
    }
}
