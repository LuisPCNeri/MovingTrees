package pt.ua.MovingTree.exceptions;

public class MunicipalityNotFoundException extends RuntimeException {
    public MunicipalityNotFoundException(Long id) {
        super("Municipality not found: " + id);
    }
}
