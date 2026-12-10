package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.Notification;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.NotificationNotFoundException;
import pt.ua.MovingTree.repositories.NotificationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class NotificationReadServiceTest {
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private NotificationReadService service;

    @Test
    @DisplayName("Marks the current user's unread notification as read")
    @Requirement("MT-180")
    void marksNotificationAsRead() {
        when(callerGuard.requireCallerUserId()).thenReturn(7L);
        Notification notification = notification(2L, 7L, false);
        when(notificationRepository.findById(2L)).thenReturn(Optional.of(notification));

        service.markRead(2L);

        assertTrue(notification.isRead());
        verify(callerGuard).requireCallerUserId();
    }

    @Test
    @DisplayName("Marking an already read notification is idempotent")
    @Requirement("MT-180")
    void markingAlreadyReadNotificationIsIdempotent() {
        when(callerGuard.requireCallerUserId()).thenReturn(7L);
        Notification notification = notification(2L, 7L, true);
        when(notificationRepository.findById(2L)).thenReturn(Optional.of(notification));

        service.markRead(2L);
        service.markRead(2L);

        assertTrue(notification.isRead());
        verify(notificationRepository, times(2)).findById(2L);
    }

    @Test
    @DisplayName("Rejects a notification owned by another user")
    @Requirement("MT-180")
    void rejectsNotificationOwnedByAnotherUser() {
        when(callerGuard.requireCallerUserId()).thenReturn(7L);
        Notification notification = notification(2L, 8L, false);
        when(notificationRepository.findById(2L)).thenReturn(Optional.of(notification));

        assertThrows(ForbiddenOperationException.class, () -> service.markRead(2L));

        assertFalse(notification.isRead());
    }

    @Test
    @DisplayName("Rejects an unknown notification")
    @Requirement("MT-180")
    void rejectsUnknownNotification() {
        when(callerGuard.requireCallerUserId()).thenReturn(7L);
        when(notificationRepository.findById(2L)).thenReturn(Optional.empty());

        assertThrows(NotificationNotFoundException.class, () -> service.markRead(2L));
    }

    private Notification notification(long id, long recipientId, boolean read) {
        AppUser recipient = mock(AppUser.class);
        when(recipient.getId()).thenReturn(recipientId);
        Notification notification = new Notification(recipient, "VEHICLE_FAULT", "MT-1");
        ReflectionTestUtils.setField(notification, "id", id);
        ReflectionTestUtils.setField(notification, "read", read);
        return notification;
    }
}
