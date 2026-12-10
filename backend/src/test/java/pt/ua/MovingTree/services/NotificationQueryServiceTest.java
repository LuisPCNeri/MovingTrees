package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.dtos.NotificationResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.entities.Notification;
import pt.ua.MovingTree.exceptions.InvalidPagingException;
import pt.ua.MovingTree.repositories.NotificationRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
class NotificationQueryServiceTest {
    @Mock
    private NotificationRepository notificationRepository;
    @Mock
    private CallerGuard callerGuard;
    @InjectMocks
    private NotificationQueryService service;

    @Test
    @DisplayName("Returns only unread notifications for the current user when unread filter is enabled")
    @Requirement("MT-180")
    void returnsOnlyUnreadNotificationsWhenFilterEnabled() {
        when(callerGuard.requireCallerUserId()).thenReturn(7L);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        Notification notification = notification(2L, "VEHICLE_FAULT", "MT-1", false,
                "2026-01-01T09:00:00Z");
        when(notificationRepository.findByRecipient_IdAndReadFalseOrderByCreatedAtDescIdDesc(
                eq(7L), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(notification), PageRequest.of(0, 10), 1));

        PagedResponse<NotificationResponse> response = service.listForCurrentUser(true, 0, 10);

        assertEquals(1, response.totalElements());
        assertEquals(List.of(2L), response.content().stream().map(NotificationResponse::id).toList());
        assertFalse(response.content().getFirst().read());
        verify(notificationRepository)
                .findByRecipient_IdAndReadFalseOrderByCreatedAtDescIdDesc(eq(7L), eq(pageable.getValue()));
        verify(callerGuard).requireCallerUserId();
    }

    @Test
    @DisplayName("Returns all notifications for the current user when unread filter is disabled")
    @Requirement("MT-180")
    void returnsAllNotificationsWhenFilterDisabled() {
        when(callerGuard.requireCallerUserId()).thenReturn(7L);
        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        Notification unread = notification(3L, "VEHICLE_FAULT", "MT-3", false,
                "2026-01-01T10:00:00Z");
        Notification read = notification(2L, "VEHICLE_FAULT", "MT-2", true,
                "2026-01-01T09:00:00Z");
        when(notificationRepository.findByRecipient_IdOrderByCreatedAtDescIdDesc(
                eq(7L), pageable.capture()))
                .thenReturn(new PageImpl<>(List.of(unread, read), PageRequest.of(0, 10), 2));

        PagedResponse<NotificationResponse> response = service.listForCurrentUser(false, 0, 10);

        assertEquals(2, response.totalElements());
        assertEquals(List.of(3L, 2L),
                response.content().stream().map(NotificationResponse::id).toList());
        assertFalse(response.content().getFirst().read());
        assertTrue(response.content().get(1).read());
        verify(notificationRepository)
                .findByRecipient_IdOrderByCreatedAtDescIdDesc(eq(7L), eq(pageable.getValue()));
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101"})
    @DisplayName("Rejects invalid paging before resolving the caller")
    void rejectsInvalidPaging(int page, int size) {
        assertThrows(InvalidPagingException.class, () -> service.listForCurrentUser(false, page, size));

        verifyNoInteractions(callerGuard, notificationRepository);
    }

    private Notification notification(
            long id, String type, String reference, boolean read, String createdAt) {
        Notification notification = new Notification(null, type, reference);
        ReflectionTestUtils.setField(notification, "id", id);
        ReflectionTestUtils.setField(notification, "read", read);
        ReflectionTestUtils.setField(notification, "createdAt", Instant.parse(createdAt));
        return notification;
    }
}
