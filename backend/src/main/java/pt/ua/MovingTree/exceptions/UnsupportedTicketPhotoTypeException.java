package pt.ua.MovingTree.exceptions;

public class UnsupportedTicketPhotoTypeException extends RuntimeException {
    public UnsupportedTicketPhotoTypeException() {
        super("Photo must be a JPEG, PNG, or WebP image");
    }
}
