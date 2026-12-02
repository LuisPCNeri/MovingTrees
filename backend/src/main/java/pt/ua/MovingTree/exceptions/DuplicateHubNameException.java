package pt.ua.MovingTree.exceptions;

public class DuplicateHubNameException extends RuntimeException {
    public DuplicateHubNameException(String name) {
        super("Hub name already exists in the municipality: " + name);
    }
}
