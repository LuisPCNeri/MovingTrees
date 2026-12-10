package pt.ua.MovingTree.dtos;

import java.time.Instant;
import pt.ua.MovingTree.entities.Notification;

public record NotificationResponse(
        Long id,
        String type,
        String reference,
        boolean read,
        Instant createdAt) {

    public static NotificationResponse from(Notification notification) {
        return new NotificationResponse(
                notification.getId(),
                notification.getType(),
                notification.getReference(),
                notification.isRead(),
                notification.getCreatedAt());
    }
}
