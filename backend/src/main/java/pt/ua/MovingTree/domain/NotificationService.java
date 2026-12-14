package pt.ua.MovingTree.domain;

import pt.ua.MovingTree.entities.Vehicle;

public interface NotificationService {
    void notifyOperators(Vehicle vehicle, String notificationType, String reference);
}
