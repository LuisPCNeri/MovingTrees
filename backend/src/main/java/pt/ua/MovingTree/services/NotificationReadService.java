package pt.ua.MovingTree.services;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.entities.Notification;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.NotificationNotFoundException;
import pt.ua.MovingTree.repositories.NotificationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class NotificationReadService {
    private final NotificationRepository notificationRepository;
    private final CallerGuard callerGuard;

    public NotificationReadService(
            NotificationRepository notificationRepository, CallerGuard callerGuard) {
        this.notificationRepository = notificationRepository;
        this.callerGuard = callerGuard;
    }

    public void markRead(Long notificationId) {
        Long userId = callerGuard.requireCallerUserId();
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new NotificationNotFoundException(notificationId));
        if (!notification.getRecipient().getId().equals(userId)) {
            throw new ForbiddenOperationException("Notification does not belong to the current user");
        }
        notification.markRead();
    }
}
