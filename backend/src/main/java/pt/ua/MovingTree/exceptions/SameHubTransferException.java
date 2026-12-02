package pt.ua.MovingTree.exceptions;

public class SameHubTransferException extends RuntimeException {
    public SameHubTransferException(Long hubId) {
        super("Vehicle is already assigned to hub: " + hubId);
    }
}
