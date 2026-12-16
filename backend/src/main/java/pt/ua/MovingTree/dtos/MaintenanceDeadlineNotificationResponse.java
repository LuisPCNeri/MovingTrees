package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.MaintenanceDeadlineNotification;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;

public record MaintenanceDeadlineNotificationResponse(
        Long id,
        Long ticketId,
        MaintenanceDeadlineNotificationType type,
        String message,
        Long remainingSeconds,
        Instant createdAt) {

    public static MaintenanceDeadlineNotificationResponse from(MaintenanceDeadlineNotification notification) {
        return new MaintenanceDeadlineNotificationResponse(
                notification.getId(),
                notification.getTicket().getId(),
                notification.getType(),
                notification.getMessage(),
                notification.getRemainingSeconds(),
                notification.getCreatedAt());
    }
}
