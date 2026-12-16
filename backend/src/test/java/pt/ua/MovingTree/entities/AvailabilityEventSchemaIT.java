package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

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
import pt.ua.MovingTree.enums.AvailabilityStatus;
import pt.ua.MovingTree.repositories.AvailabilityEventRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Availability event schema integration tests")
class AvailabilityEventSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private AvailabilityEventRepository availabilityEventRepository;

    @Test
    @DisplayName("Migration creates the availability event table with its columns and constraints")
    void migrationCreatesTheAvailabilityEventTable() {
        assertEquals(Set.of("id", "vehicle_id", "from_status", "to_status", "reason", "occurred_at"),
                columns("availability_event"));

        assertEquals("YES", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'availability_event'
                  and column_name = 'from_status'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'availability_event'
                  and column_name = 'to_status'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'availability_event'
                  and column_name = 'occurred_at'
                """, String.class));
        assertEquals("timestamp with time zone", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'availability_event'
                  and column_name = 'occurred_at'
                """, String.class));

        assertTrue(constraints("availability_event").containsAll(
                Set.of("availability_event_pkey", "fk_availability_event_vehicle")));
        assertTrue(indexes("availability_event").contains("ix_availability_event_vehicle_time"));
    }

    @Test
    @DisplayName("Availability events require an existing vehicle and protect its history")
    void availabilityEventsRequireAnExistingVehicleAndProtectItsHistory() {
        long vehicleId = createVehicle("availability-event-fk");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertEvent(999999L, null, "UNAVAILABLE", "unknown vehicle", null));
        insertEvent(vehicleId, "AVAILABLE", "UNAVAILABLE", "low battery", null);

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from availability_event where vehicle_id = ?
                """, Integer.class, vehicleId));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("delete from vehicle where id = ?", vehicleId));
    }

    @Test
    @DisplayName("Availability history is returned in chronological order with insertion order as tie-breaker")
    void availabilityHistoryIsReturnedInChronologicalOrder() {
        long vehicleId = createVehicle("availability-event-order");
        insertEvent(vehicleId, null, "UNAVAILABLE", "fault", "2030-01-01T10:00:00Z");
        insertEvent(vehicleId, "UNAVAILABLE", "UNAVAILABLE", "fault persists", "2030-01-01T09:00:00Z");
        insertEvent(vehicleId, "UNAVAILABLE", "AVAILABLE", "recovered", "2030-01-01T09:00:00Z");
        insertEvent(vehicleId, "AVAILABLE", "UNAVAILABLE", "battery", "2030-01-01T11:00:00Z");

        List<AvailabilityEvent> history =
                availabilityEventRepository.findByVehicle_IdOrderByOccurredAtAscIdAsc(vehicleId);

        assertEquals(List.of("fault persists", "recovered", "fault", "battery"),
                history.stream().map(AvailabilityEvent::getReason).toList());
        assertNull(history.get(2).getFromStatus());
        assertEquals(AvailabilityStatus.UNAVAILABLE, history.get(2).getToStatus());
        assertTrue(history.get(0).getId() < history.get(1).getId());
    }

    private long createVehicle(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = municipality(jdbc, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, suffix + "-type", municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix + "-hub");
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix + "-vehicle", typeId, hubId, municipalityId);
    }

    private void insertEvent(
            long vehicleId, String fromStatus, String toStatus, String reason, String occurredAt) {
        if (occurredAt == null) {
            jdbc.update("""
                    insert into availability_event (vehicle_id, from_status, to_status, reason)
                    values (?, ?, ?, ?)
                    """, vehicleId, fromStatus, toStatus, reason);
        } else {
            jdbc.update("""
                    insert into availability_event (vehicle_id, from_status, to_status, reason, occurred_at)
                    values (?, ?, ?, ?, ?::timestamptz)
                    """, vehicleId, fromStatus, toStatus, reason, occurredAt);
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
