package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DisplayName("Notification read integration tests")
class NotificationReadIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Marks a notification read, decreases the unread count, and is idempotent")
    void marksNotificationReadAndDecreasesUnreadCount() throws Exception {
        Fixture fixture = fixture("notification-read");
        long notificationId = insertNotification(
                fixture.operatorId(), "VEHICLE_FAULT", "vehicle:unread", false, "2030-01-01T10:00:00Z");
        insertNotification(
                fixture.operatorId(), "VEHICLE_FAULT", "vehicle:other-unread", false, "2030-01-01T09:00:00Z");

        mockMvc.perform(get("/notifications")
                        .session(operatorSession(fixture))
                        .param("unread", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(patch("/notifications/{id}/read", notificationId)
                        .session(operatorSession(fixture)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/notifications")
                        .session(operatorSession(fixture))
                        .param("unread", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].reference").value("vehicle:other-unread"));

        mockMvc.perform(get("/notifications").session(operatorSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].read").value(true));

        mockMvc.perform(patch("/notifications/{id}/read", notificationId)
                        .session(operatorSession(fixture)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/notifications")
                        .session(operatorSession(fixture))
                        .param("unread", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("Returns 403 and leaves another user's notification unread")
    void rejectsNotificationOwnedByAnotherUser() throws Exception {
        Fixture fixture = fixture("notification-read-forbidden");
        long notificationId = insertNotification(
                fixture.otherOperatorId(), "VEHICLE_FAULT", "vehicle:other", false,
                "2030-01-01T10:00:00Z");

        mockMvc.perform(patch("/notifications/{id}/read", notificationId)
                        .session(operatorSession(fixture)))
                .andExpect(status().isForbidden());

        assertFalse(jdbc.queryForObject(
                "select read from notification where id = ?", Boolean.class, notificationId));
    }

    @Test
    @Requirement("MT-30")
    @DisplayName("Hides a notification that belongs to another municipality")
    void hidesNotificationFromAnotherMunicipality() throws Exception {
        Fixture caller = fixture("notification-read-caller");
        Fixture otherMunicipality = fixture("notification-read-other-municipality");
        long notificationId = insertNotification(
                otherMunicipality.operatorId(), "VEHICLE_FAULT", "vehicle:other-municipality", false,
                "2030-01-01T10:00:00Z");

        mockMvc.perform(patch("/notifications/{id}/read", notificationId)
                        .session(operatorSession(caller)))
                .andExpect(status().isNotFound());

        assertFalse(jdbc.queryForObject(
                "select read from notification where id = ?", Boolean.class, notificationId));
    }

    @Test
    @DisplayName("Returns 404 for an unknown notification")
    void returnsNotFoundForUnknownNotification() throws Exception {
        Fixture fixture = fixture("notification-read-not-found");

        mockMvc.perform(patch("/notifications/{id}/read", 999999L)
                        .session(operatorSession(fixture)))
                .andExpect(status().isNotFound());
    }

    private Fixture fixture(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix);
        long operatorId = operator(municipalityId, teamId, suffix + "-operator");
        long otherOperatorId = operator(municipalityId, teamId, suffix + "-other");
        return new Fixture(municipalityId, operatorId, otherOperatorId);
    }

    private long operator(long municipalityId, long teamId, String username) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username);
    }

    private long insertNotification(
            long recipientId, String type, String reference, boolean read, String createdAt) {
        return jdbc.queryForObject("""
                insert into notification (recipient_id, notification_type, reference, read, created_at)
                values (?, ?, ?, ?, ?::timestamptz) returning id
                """, Long.class, recipientId, type, reference, read, createdAt);
    }

    private MockHttpSession operatorSession(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        return session;
    }

    private record Fixture(long municipalityId, long operatorId, long otherOperatorId) {
    }
}
