package pt.ua.MovingTree.exceptions;

public class DashboardAlertNotFoundException extends RuntimeException {
    public DashboardAlertNotFoundException(Long alertId) {
        super("Dashboard alert " + alertId + " was not found");
    }
}
