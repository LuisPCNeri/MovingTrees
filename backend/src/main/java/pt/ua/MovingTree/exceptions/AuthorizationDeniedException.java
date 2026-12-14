package pt.ua.MovingTree.exceptions;

/**
 * Raised by the method-level authorization layer when the caller lacks the
 * required role or municipality. The API maps it to an empty 403 response.
 */
public class AuthorizationDeniedException extends RuntimeException {
    public AuthorizationDeniedException() {
        super("Access denied");
    }
}
