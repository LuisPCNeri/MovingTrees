package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.enums.VehicleStatus;
import pt.ua.MovingTree.repositories.VehicleStatusEventRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
class VehicleStatusEventSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private VehicleStatusEventRepository statusEventRepository;

    @Test
    @DisplayName("Migration creates the vehicle status history table with its columns and constraints")
    void migrationCreatesTheVehicleStatusHistoryTable() {
        assertEquals(Set.of("id", "vehicle_id", "from_status", "to_status", "reason", "occurred_at"),
                columns("vehicle_status_event"));

        assertEquals("YES", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle_status_event'
                  and column_name = 'from_status'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle_status_event'
                  and column_name = 'to_status'
                """, String.class));
        assertEquals("timestamp with time zone", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle_status_event'
                  and column_name = 'occurred_at'
                """, String.class));

        assertTrue(constraints("vehicle_status_event").containsAll(
                Set.of("vehicle_status_event_pkey", "fk_vehicle_status_event_vehicle")));
        assertTrue(indexes("vehicle_status_event").contains("ix_vehicle_status_event_vehicle_time"));
    }

    @Test
    @DisplayName("Status events require an existing vehicle and protect its history")
    void statusEventsRequireAnExistingVehicleAndProtectItsHistory() {
        long vehicleId = createVehicle("vehicle-status-fk", "vehicle-status-fk");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertEvent(999999L, null, "AVAILABLE", "unknown vehicle"));
        insertEvent(vehicleId, null, "AVAILABLE", "created");

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle_status_event where vehicle_id = ?
                """, Integer.class, vehicleId));
        assertThrows(DataIntegrityViolationException.class,
                () -> jdbc.update("delete from vehicle where id = ?", vehicleId));
    }

    @Test
    @DisplayName("History is returned in chronological order with insertion order as tie-breaker")
    void historyIsReturnedInChronologicalOrder() {
        long vehicleId = createVehicle("vehicle-status-order", "vehicle-status-order");
        insertEventAt(vehicleId, null, "AVAILABLE", "created", "2024-01-01T08:00:00Z");
        insertEventAt(vehicleId, "AVAILABLE", "RESERVED", "reserved", "2024-01-01T09:00:00Z");
        insertEventAt(vehicleId, "RESERVED", "IN_USE", "started", "2024-01-01T09:00:00Z");
        insertEventAt(vehicleId, "IN_USE", "AVAILABLE", "returned", "2024-01-01T10:00:00Z");

        List<VehicleStatusEvent> history =
                statusEventRepository.findByVehicle_IdOrderByOccurredAtAscIdAsc(vehicleId);

        assertEquals(List.of(
                VehicleStatus.AVAILABLE,
                VehicleStatus.RESERVED,
                VehicleStatus.IN_USE,
                VehicleStatus.AVAILABLE), history.stream().map(VehicleStatusEvent::getToStatus).toList());
        assertNull(history.getFirst().getFromStatus());
        assertEquals(VehicleStatus.RESERVED, history.get(2).getFromStatus());
    }

    @Test
    @DisplayName("History survives later status changes and soft deletion")
    void historySurvivesStatusChangesAndSoftDeletion() {
        long vehicleId = createVehicle("vehicle-status-survives", "vehicle-status-survives");
        insertEvent(vehicleId, null, "AVAILABLE", "created");
        insertEvent(vehicleId, "AVAILABLE", "MAINTENANCE", "maintenance");

        jdbc.update("update vehicle set status = 'MAINTENANCE' where id = ?", vehicleId);
        jdbc.update("update vehicle set status = 'AVAILABLE' where id = ?", vehicleId);
        jdbc.update("update vehicle set deleted = true where id = ?", vehicleId);

        List<VehicleStatusEvent> history =
                statusEventRepository.findByVehicle_IdOrderByOccurredAtAscIdAsc(vehicleId);

        assertEquals(2, history.size());
        assertEquals(List.of(VehicleStatus.AVAILABLE, VehicleStatus.MAINTENANCE),
                history.stream().map(VehicleStatusEvent::getToStatus).toList());
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from vehicle_status_event e
                join vehicle v on v.id = e.vehicle_id
                where e.vehicle_id = ? and v.deleted = true
                """, Integer.class, vehicleId));
    }

    private long createVehicle(String municipalityName, String suffix) {
        long municipalityId = municipality(jdbc, municipalityName);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, suffix + "-type", municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, code, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix + "-hub");
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix + "-vehicle", typeId, hubId, municipalityId);
    }

    private void insertEvent(long vehicleId, String fromStatus, String toStatus, String reason) {
        jdbc.update("""
                insert into vehicle_status_event (vehicle_id, from_status, to_status, reason)
                values (?, ?, ?, ?)
                """, vehicleId, fromStatus, toStatus, reason);
    }

    private void insertEventAt(
            long vehicleId, String fromStatus, String toStatus, String reason, String occurredAt) {
        jdbc.update("""
                insert into vehicle_status_event (vehicle_id, from_status, to_status, reason, occurred_at)
                values (?, ?, ?, ?, ?::timestamptz)
                """, vehicleId, fromStatus, toStatus, reason, occurredAt);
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
