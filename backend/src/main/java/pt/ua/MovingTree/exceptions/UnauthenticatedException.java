package pt.ua.MovingTree.exceptions;

public class UnauthenticatedException extends RuntimeException {
    public UnauthenticatedException() {
        super("Authentication required");
    }
}
