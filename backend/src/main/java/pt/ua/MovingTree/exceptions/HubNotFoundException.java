package pt.ua.MovingTree.exceptions;

public class HubNotFoundException extends RuntimeException {
    public HubNotFoundException(Long id) {
        super("Hub not found: " + id);
    }
}
