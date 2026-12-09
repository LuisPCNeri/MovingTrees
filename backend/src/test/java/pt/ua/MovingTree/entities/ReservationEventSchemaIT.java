package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.repositories.ReservationEventRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Reservation event schema integration tests")
class ReservationEventSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ReservationEventRepository reservationEventRepository;

    @Test
    @DisplayName("Migration creates the reservation event history table with its columns and constraints")
    void migrationCreatesTheReservationEventHistoryTable() {
        assertEquals(Set.of("id", "reservation_id", "status", "occurred_at"), columns("reservation_event"));

        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'reservation_event'
                  and column_name = 'reservation_id'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'reservation_event'
                  and column_name = 'status'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'reservation_event'
                  and column_name = 'occurred_at'
                """, String.class));
        assertEquals("timestamp with time zone", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'reservation_event'
                  and column_name = 'occurred_at'
                """, String.class));

        assertTrue(constraints("reservation_event").containsAll(
                Set.of("reservation_event_pkey", "fk_reservation_event_reservation",
                        "ck_reservation_event_status")));
        assertTrue(indexes("reservation_event").contains("ix_reservation_event_reservation_time"));
    }

    @Test
    @DisplayName("Events require an existing reservation and protect its history")
    void eventsRequireAnExistingReservationAndProtectItsHistory() {
        long reservationId = reservation("reservation-event-fk");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertEvent(999999L, "CONFIRMED", null));
        insertEvent(reservationId, "CONFIRMED", null);

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation_event where reservation_id = ?
                """, Integer.class, reservationId));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("delete from reservation where id = ?", reservationId));
    }

    @Test
    @DisplayName("Database rejects an unknown reservation status")
    void rejectsUnknownStatus() {
        long reservationId = reservation("reservation-event-status");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertEvent(reservationId, "UNKNOWN", null));
    }

    @Test
    @DisplayName("Cancelled and expired events keep their recorded timestamps")
    @Requirement("MT-38")
    void cancelledAndExpiredEventsKeepTheirTimestamps() {
        long reservationId = reservation("reservation-event-cancelled-expired");
        insertEvent(reservationId, "CONFIRMED", "2026-01-01T08:00:00Z");
        insertEvent(reservationId, "CANCELLED", "2026-01-01T08:30:00Z");
        insertEvent(reservationId, "EXPIRED", "2026-01-01T09:00:00Z");

        jdbc.update("update reservation set status = 'EXPIRED' where id = ?", reservationId);

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'CANCELLED' and occurred_at = ?::timestamptz
                """, Integer.class, reservationId, "2026-01-01T08:30:00Z"));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'EXPIRED' and occurred_at = ?::timestamptz
                """, Integer.class, reservationId, "2026-01-01T09:00:00Z"));
        assertEquals(3, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and occurred_at is not null
                """, Integer.class, reservationId));
    }

    @Test
    @DisplayName("History is returned in chronological order with insertion order as tie-breaker")
    void historyIsReturnedInChronologicalOrder() {
        long reservationId = reservation("reservation-event-order");
        insertEvent(reservationId, "EXPIRED", "2026-01-01T10:00:00Z");
        insertEvent(reservationId, "CONFIRMED", "2026-01-01T08:00:00Z");
        insertEvent(reservationId, "IN_PROGRESS", "2026-01-01T09:00:00Z");
        insertEvent(reservationId, "COMPLETED", "2026-01-01T09:00:00Z");

        List<ReservationEvent> history =
                reservationEventRepository.findByReservation_IdOrderByOccurredAtAscIdAsc(reservationId);

        assertEquals(List.of(
                ReservationStatus.CONFIRMED,
                ReservationStatus.IN_PROGRESS,
                ReservationStatus.COMPLETED,
                ReservationStatus.EXPIRED), history.stream().map(ReservationEvent::getStatus).toList());
        assertTrue(history.get(1).getId() < history.get(2).getId());
    }

    private long reservation(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, ?) returning id
                """, Long.class, municipalityId, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix);
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix, typeId, hubId, municipalityId);
        long userId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        return jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, '2030-01-01T10:00:00Z', '2030-01-01T11:00:00Z', 120, 25, 15)
                returning id
                """, Long.class, municipalityId, vehicleId, userId, teamId);
    }

    private void insertEvent(long reservationId, String status, String occurredAt) {
        if (occurredAt == null) {
            jdbc.update("""
                    insert into reservation_event (reservation_id, status) values (?, ?)
                    """, reservationId, status);
        } else {
            jdbc.update("""
                    insert into reservation_event (reservation_id, status, occurred_at)
                    values (?, ?, ?::timestamptz)
                    """, reservationId, status, occurredAt);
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
