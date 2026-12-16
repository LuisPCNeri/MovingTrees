package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Automatic maintenance ticket schema integration tests")
class AutomaticTicketSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates the partial index and telemetry fault link table")
    void migrationCreatesPartialIndexAndTelemetryLinkTable() {
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_indexes
                    where schemaname = current_schema()
                      and indexname = 'uq_maintenance_ticket_open_vehicle_fault'
                      and indexdef ilike '%where%'
                      and indexdef ilike '%closed%'
                )
                """, Boolean.class));
        assertEquals(Set.of(
                        "id", "municipality_id", "ticket_id", "telemetry_event_id", "telemetry_event_time",
                        "fault_type", "fault_severity", "linked_at"),
                columns("maintenance_ticket_telemetry_event"));
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_constraint
                    where conrelid = 'maintenance_ticket_telemetry_event'::regclass
                      and confrelid = 'maintenance_ticket'::regclass
                )
                """, Boolean.class));
        assertFalse(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_constraint
                    where conrelid = 'maintenance_ticket_telemetry_event'::regclass
                      and confrelid = 'telemetry_event'::regclass
                )
                """, Boolean.class));
    }

    @Test
    @DisplayName("Database rejects a second open ticket for the same vehicle and fault but permits one after close")
    void enforcesOneOpenTicketPerVehicleAndFault() {
        Fixture fixture = fixture("one-open-fault-ticket");
        long first = insertTicket(fixture);

        assertThrows(DataIntegrityViolationException.class, () -> insertTicket(fixture));

        jdbc.update("""
                update maintenance_ticket
                set status = 'CLOSED', started_at = CURRENT_TIMESTAMP,
                    resolved_at = CURRENT_TIMESTAMP, closed_at = CURRENT_TIMESTAMP
                where id = ?
                """, first);

        insertTicket(fixture);
    }

    @Test
    @DisplayName("Telemetry event snapshots remain linkable after source event retention")
    void storesFaultSnapshotWithoutTelemetryForeignKey() {
        Fixture fixture = fixture("fault-snapshot");
        long ticketId = insertTicket(fixture);
        OffsetDateTime eventTime = OffsetDateTime.of(2030, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC);

        jdbc.update("""
                insert into maintenance_ticket_telemetry_event (
                    municipality_id, ticket_id, telemetry_event_id, telemetry_event_time, fault_type, fault_severity
                ) values (?, ?, 7001, ?, 'motor_overheat', 'CRITICAL')
                """, fixture.municipalityId(), ticketId, eventTime);

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into maintenance_ticket_telemetry_event (
                    municipality_id, ticket_id, telemetry_event_id, telemetry_event_time, fault_type, fault_severity
                ) values (?, ?, 7001, ?, 'motor_overheat', 'CRITICAL')
                """, fixture.municipalityId(), ticketId, eventTime));
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from maintenance_ticket_telemetry_event
                    where telemetry_event_id = 7001 and fault_type = 'motor_overheat'
                )
                """, Boolean.class));
    }

    private Set<String> columns(String table) {
        return jdbc.queryForList("""
                select column_name from information_schema.columns
                where table_schema = current_schema() and table_name = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }

    private Fixture fixture(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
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
        return new Fixture(municipalityId, vehicleId);
    }

    private long insertTicket(Fixture fixture) {
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source
                ) values (?, ?, 'brake_failure', 'HIGH', CURRENT_TIMESTAMP, 'OPEN', 'MANUAL') returning id
                """, Long.class, fixture.municipalityId(), fixture.vehicleId());
    }

    private record Fixture(long municipalityId, long vehicleId) {
    }
}
