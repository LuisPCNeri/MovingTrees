package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
@DisplayName("Maintenance ticket schema integration tests")
class MaintenanceTicketSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates maintenance tickets and ordered ticket history")
    void migrationCreatesTicketAndEventTables() {
        assertEquals(Set.of(
                "id", "municipality_id", "vehicle_id", "type", "severity", "deadline", "assignee_id", "status",
                "source", "started_at", "resolved_at", "closed_at", "created_at", "updated_at", "description",
                "reporter_id", "photo_key", "photo_content_type"),
                columns("maintenance_ticket"));
        assertEquals(Set.of(
                        "id", "municipality_id", "ticket_id", "event_type", "actor_id", "previous_status",
                        "new_status", "previous_assignee_id", "new_assignee_id", "occurred_at"),
                columns("ticket_event"));
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_indexes
                    where schemaname = current_schema()
                      and indexname = 'ix_ticket_event_history'
                )
                """, Boolean.class));
    }

    @Test
    @DisplayName("Database rejects unsupported ticket status and severity values")
    void rejectsUnsupportedTicketStatusAndSeverity() {
        Fixture fixture = fixture("invalid-enums");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertTicket(fixture, "BROKEN", "HIGH", fixture.vehicleId(), null));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTicket(fixture, "OPEN", "URGENT", fixture.vehicleId(), null));
    }

    @Test
    @DisplayName("Database keeps ticket vehicles and assigned technicians in the same municipality")
    void enforcesVehicleAndTechnicianMunicipalityForeignKeys() {
        Fixture first = fixture("first-municipality");
        Fixture second = fixture("second-municipality");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertTicket(first, "OPEN", "HIGH", second.vehicleId(), null));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertTicket(first, "OPEN", "HIGH", first.vehicleId(), second.technicianId()));
    }

    @Test
    @DisplayName("Field report tickets require a description and reporter from the same municipality")
    void enforcesFieldReportDetailsAndReporterMunicipality() {
        Fixture first = fixture("report-first-municipality");
        Fixture second = fixture("report-second-municipality");

        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source, description, reporter_id
                ) values (?, ?, 'other', 'MEDIUM', CURRENT_TIMESTAMP, 'OPEN', 'FIELD_REPORT', '', ?)
                """, first.municipalityId(), first.vehicleId(), first.operatorId()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source, description, reporter_id
                ) values (?, ?, 'other', 'MEDIUM', CURRENT_TIMESTAMP, 'OPEN', 'FIELD_REPORT', 'Broken', ?)
                """, first.municipalityId(), first.vehicleId(), second.operatorId()));
    }

    @Test
    @DisplayName("Ticket history is returned oldest first with a stable tie break")
    void ordersTicketHistoryChronologically() {
        Fixture fixture = fixture("history-order");
        long ticketId = insertTicket(fixture, "OPEN", "LOW", fixture.vehicleId(), null);
        OffsetDateTime earlier = OffsetDateTime.of(2030, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime later = earlier.plusMinutes(1);
        long laterId = insertEvent(fixture, ticketId, later);
        long earlierId = insertEvent(fixture, ticketId, earlier);

        assertEquals(java.util.List.of(earlierId, laterId), jdbc.queryForList("""
                select id from ticket_event where ticket_id = ? order by occurred_at asc, id asc
                """, Long.class, ticketId));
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
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix);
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
        long technicianId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_TECHNICIAN', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        long operatorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix + "-operator", suffix + "-operator");
        return new Fixture(municipalityId, vehicleId, technicianId, operatorId);
    }

    private long insertTicket(Fixture fixture, String status, String severity, long vehicleId, Long assigneeId) {
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, assignee_id, status, source
                ) values (?, ?, 'brake_failure', ?, CURRENT_TIMESTAMP, ?, ?, 'MANUAL') returning id
                """, Long.class, fixture.municipalityId(), vehicleId, severity, assigneeId, status);
    }

    private long insertEvent(Fixture fixture, long ticketId, OffsetDateTime occurredAt) {
        return jdbc.queryForObject("""
                insert into ticket_event (municipality_id, ticket_id, event_type, actor_id, occurred_at)
                values (?, ?, 'CREATED', ?, ?) returning id
                """, Long.class, fixture.municipalityId(), ticketId, fixture.operatorId(), occurredAt);
    }

    private record Fixture(long municipalityId, long vehicleId, long technicianId, long operatorId) {
    }
}
