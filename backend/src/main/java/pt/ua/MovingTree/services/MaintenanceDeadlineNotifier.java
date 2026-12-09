package pt.ua.MovingTree.services;

import java.time.Duration;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;

public interface MaintenanceDeadlineNotifier {
    void notify(
            AppUser recipient,
            MaintenanceTicket ticket,
            MaintenanceDeadlineNotificationType type,
            Duration remaining);
}
