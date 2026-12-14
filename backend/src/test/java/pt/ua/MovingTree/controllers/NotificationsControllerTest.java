package pt.ua.MovingTree.controllers;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.dtos.NotificationResponse;
import pt.ua.MovingTree.dtos.PagedResponse;
import pt.ua.MovingTree.exceptions.ForbiddenOperationException;
import pt.ua.MovingTree.exceptions.NotificationNotFoundException;
import pt.ua.MovingTree.services.MaintenanceNotificationQueryService;
import pt.ua.MovingTree.services.NotificationQueryService;
import pt.ua.MovingTree.services.NotificationReadService;

@WebMvcTest(controllers = NotificationsController.class)
@Import(ApiExceptionHandler.class)
@DisplayName("Notifications controller MockMvc tests")
class NotificationsControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private NotificationQueryService notificationQueryService;
    @MockitoBean
    private NotificationReadService notificationReadService;
    @MockitoBean
    private MaintenanceNotificationQueryService maintenanceNotificationQueryService;

    @Test
    @DisplayName("GET /notifications returns the current user's paged notifications")
    void returnsPagedNotifications() throws Exception {
        when(notificationQueryService.listForCurrentUser(true, 1, 2)).thenReturn(new PagedResponse<>(
                List.of(new NotificationResponse(4L, "VEHICLE_FAULT", "MT-4", false,
                        Instant.parse("2026-01-01T10:00:00Z"))),
                1, 2, 3, 2));

        mockMvc.perform(get("/notifications")
                        .param("unread", "true")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].id").value(4))
                .andExpect(jsonPath("$.content[0].type").value("VEHICLE_FAULT"))
                .andExpect(jsonPath("$.content[0].reference").value("MT-4"))
                .andExpect(jsonPath("$.content[0].read").value(false))
                .andExpect(jsonPath("$.content[0].createdAt").value("2026-01-01T10:00:00Z"));

        verify(notificationQueryService).listForCurrentUser(true, 1, 2);
    }

    @Test
    @DisplayName("PATCH /notifications/{id}/read returns 204 and marks the notification read")
    void marksNotificationAsRead() throws Exception {
        mockMvc.perform(patch("/notifications/42/read"))
                .andExpect(status().isNoContent());

        verify(notificationReadService).markRead(42L);
    }

    @Test
    @DisplayName("PATCH /notifications/{id}/read returns 403 for another user's notification")
    void rejectsNotificationOwnedByAnotherUser() throws Exception {
        doThrow(new ForbiddenOperationException("Notification does not belong to the current user"))
                .when(notificationReadService).markRead(42L);

        mockMvc.perform(patch("/notifications/42/read"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("PATCH /notifications/{id}/read returns 404 for an unknown notification")
    void returnsNotFoundForUnknownNotification() throws Exception {
        doThrow(new NotificationNotFoundException(42L))
                .when(notificationReadService).markRead(42L);

        mockMvc.perform(patch("/notifications/42/read"))
                .andExpect(status().isNotFound());
    }
}
