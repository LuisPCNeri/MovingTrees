package pt.ua.MovingTree.exceptions;

public class MaintenanceTicketNotFoundException extends RuntimeException {
    public MaintenanceTicketNotFoundException(Long id) {
        super("Maintenance ticket " + id + " was not found");
    }
}
