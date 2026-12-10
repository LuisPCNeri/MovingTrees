package pt.ua.MovingTree.exceptions;

public class PaymentMovementNotFoundException extends RuntimeException {
    public PaymentMovementNotFoundException(Long id) {
        super("Payment movement not found: " + id);
    }
}
