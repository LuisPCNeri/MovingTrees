package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;
import static pt.ua.MovingTree.support.IdentityTestData.team;
import static pt.ua.MovingTree.support.IdentityTestData.user;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.repositories.NotificationRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Notification schema integration tests")
class NotificationSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private NotificationRepository notificationRepository;

    @Test
    @DisplayName("Migration creates the notification table with its columns and constraints")
    void migrationCreatesTheNotificationTable() {
        assertEquals(Set.of("id", "recipient_id", "notification_type", "reference", "read", "created_at"),
                columns("notification"));

        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'notification'
                  and column_name = 'recipient_id'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'notification'
                  and column_name = 'notification_type'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'notification'
                  and column_name = 'reference'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'notification'
                  and column_name = 'read'
                """, String.class));
        assertFalse(jdbc.queryForObject("""
                select column_default from information_schema.columns
                where table_schema = current_schema() and table_name = 'notification'
                  and column_name = 'read'
                """, String.class).isBlank());
        assertEquals("timestamp with time zone", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'notification'
                  and column_name = 'created_at'
                """, String.class));

        assertTrue(constraints("notification").containsAll(
                Set.of("notification_pkey", "fk_notification_recipient")));
        assertTrue(indexes("notification").containsAll(Set.of(
                "ix_notification_recipient_time", "ix_notification_recipient_unread")));
    }

    @Test
    @DisplayName("Notifications require an existing recipient and protect their history")
    void notificationsRequireAnExistingRecipientAndProtectTheirHistory() {
        long recipientId = createUser("notification-fk");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertNotification(999999L, "VEHICLE_UNAVAILABLE", "vehicle:1", false, null));
        insertNotification(recipientId, "VEHICLE_UNAVAILABLE", "vehicle:1", false, null);

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from notification where recipient_id = ?
                """, Integer.class, recipientId));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("delete from app_user where id = ?", recipientId));
    }

    @Test
    @DisplayName("Notifications default to unread")
    void notificationsDefaultToUnread() {
        long recipientId = createUser("notification-default");
        insertNotification(recipientId, "VEHICLE_UNAVAILABLE", "vehicle:1", null, null);

        assertEquals(Boolean.FALSE, jdbc.queryForObject("""
                select read from notification where recipient_id = ?
                """, Boolean.class, recipientId));
    }

    @Test
    @DisplayName("Notifications are returned newest first with insertion order as tie-breaker")
    void notificationsAreReturnedNewestFirst() {
        long recipientId = createUser("notification-order");
        insertNotification(recipientId, "VEHICLE_UNAVAILABLE", "vehicle:1", false, "2030-01-01T08:00:00Z");
        insertNotification(recipientId, "VEHICLE_AVAILABLE", "vehicle:2", false, "2030-01-01T09:00:00Z");
        insertNotification(recipientId, "VEHICLE_UNAVAILABLE", "vehicle:3", true, "2030-01-01T09:00:00Z");
        insertNotification(recipientId, "VEHICLE_AVAILABLE", "vehicle:4", false, "2030-01-01T10:00:00Z");

        List<Notification> notifications =
                notificationRepository.findByRecipient_IdOrderByCreatedAtDescIdDesc(recipientId);

        assertEquals(List.of("vehicle:4", "vehicle:3", "vehicle:2", "vehicle:1"),
                notifications.stream().map(Notification::getReference).toList());
        assertTrue(notifications.get(1).getId() > notifications.get(2).getId());
    }

    @Test
    @DisplayName("Unread count only includes unread notifications for the recipient")
    void unreadCountOnlyIncludesUnreadNotificationsForTheRecipient() {
        long recipientId = createUser("notification-unread");
        long otherRecipientId = createUser("notification-unread-other");
        insertNotification(recipientId, "VEHICLE_UNAVAILABLE", "vehicle:1", false, null);
        insertNotification(recipientId, "VEHICLE_UNAVAILABLE", "vehicle:2", false, null);
        insertNotification(recipientId, "VEHICLE_AVAILABLE", "vehicle:3", true, null);
        insertNotification(otherRecipientId, "VEHICLE_UNAVAILABLE", "vehicle:4", false, null);

        assertEquals(2, notificationRepository.countByRecipient_IdAndReadFalse(recipientId));
        assertEquals(List.of("vehicle:2", "vehicle:1"),
                notificationRepository.findByRecipient_IdAndReadFalseOrderByCreatedAtDescIdDesc(recipientId)
                        .stream().map(Notification::getReference).toList());
    }

    private long createUser(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = municipality(jdbc, suffix);
        long teamId = team(jdbc, municipalityId, suffix + "-team");
        return user(jdbc, municipalityId, teamId, suffix, suffix, "FLEET_OPERATOR", "ACTIVE");
    }

    private void insertNotification(
            long recipientId, String type, String reference, Boolean read, String createdAt) {
        if (read == null && createdAt == null) {
            jdbc.update("""
                    insert into notification (recipient_id, notification_type, reference)
                    values (?, ?, ?)
                    """, recipientId, type, reference);
        } else if (createdAt == null) {
            jdbc.update("""
                    insert into notification (recipient_id, notification_type, reference, read)
                    values (?, ?, ?, ?)
                    """, recipientId, type, reference, read);
        } else {
            jdbc.update("""
                    insert into notification (recipient_id, notification_type, reference, read, created_at)
                    values (?, ?, ?, ?, ?::timestamptz)
                    """, recipientId, type, reference, read == null ? false : read, createdAt);
        }
    }

    private Set<String> columns(String table) {
        return jdbc.queryForList("""
                select column_name from information_schema.columns
                where table_schema = current_schema() and table_name = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }

    private Set<String> constraints(String table) {
        return jdbc.queryForList("""
                select constraint_name from information_schema.table_constraints
                where table_schema = current_schema() and table_name = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }

    private Set<String> indexes(String table) {
        return jdbc.queryForList("""
                select indexname from pg_indexes
                where schemaname = current_schema() and tablename = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }
}
