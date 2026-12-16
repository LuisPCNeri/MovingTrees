package pt.ua.MovingTree.services;

import java.time.Duration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineNotificationRepository;

@Component
@Transactional
public class InAppMaintenanceDeadlineNotifier implements MaintenanceDeadlineNotifier {
    private final MaintenanceDeadlineNotificationRepository notificationRepository;

    public InAppMaintenanceDeadlineNotifier(MaintenanceDeadlineNotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Override
    public void notify(
            AppUser recipient,
            MaintenanceTicket ticket,
            MaintenanceDeadlineNotificationType type,
            Duration remaining) {
        long remainingSeconds = remaining.getSeconds();
        String message = message(ticket.getId(), type, remaining);
        notificationRepository.insertIfAbsent(
                ticket.getMunicipality().getId(),
                ticket.getId(),
                recipient.getId(),
                type.name(),
                message,
                remainingSeconds);
    }

    private String message(long ticketId, MaintenanceDeadlineNotificationType type, Duration remaining) {
        Duration magnitude = remaining.isNegative() ? remaining.negated() : remaining;
        long hours = magnitude.toHours();
        long minutes = magnitude.toMinutesPart();
        String time = hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
        return type == MaintenanceDeadlineNotificationType.APPROACHING
                ? "Maintenance ticket #" + ticketId + " is due in " + time
                : "Maintenance ticket #" + ticketId + " is overdue by " + time;
    }
}
