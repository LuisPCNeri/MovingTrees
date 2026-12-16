package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
@DisplayName("Maintenance ticket query integration tests")
class MaintenanceTicketQueryIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Fleet operator only sees tickets from their municipality")
    @Requirement("MT-46")
    void isolatesTicketListByMunicipality() throws Exception {
        Fixture municipalityA = fixture("ticket-list-a");
        Fixture municipalityB = fixture("ticket-list-b");
        insertTicket(municipalityA, municipalityA.vehicleId(), "HIGH", "OPEN", Instant.now().plusSeconds(86_400), null);
        insertTicket(municipalityB, municipalityB.vehicleId(), "HIGH", "OPEN", Instant.now().plusSeconds(86_400), null);

        mockMvc.perform(get("/tickets")
                        .session(session(municipalityA))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].vehicleId").value(municipalityA.vehicleId()));
    }

    @Test
    @DisplayName("Filters tickets by status, severity, vehicle, assignee and overdue state")
    void filtersTicketList() throws Exception {
        Fixture fixture = fixture("ticket-filters");
        Instant past = Instant.now().minusSeconds(3_600);
        Instant future = Instant.now().plusSeconds(86_400);
        insertTicket(fixture, fixture.vehicleId(), "HIGH", "OPEN", past, fixture.technicianId());
        insertTicket(fixture, fixture.vehicleId(), "battery_failure", "LOW", "OPEN", future, null);
        insertTicket(fixture, fixture.otherVehicleId(), "HIGH", "OPEN", past, fixture.technicianId());
        insertTicket(fixture, fixture.vehicleId(), "HIGH", "CLOSED", past, null);

        mockMvc.perform(get("/tickets")
                        .session(session(fixture))
                        .param("status", "OPEN")
                        .param("severity", "HIGH")
                        .param("vehicleId", Long.toString(fixture.vehicleId()))
                        .param("assigneeId", Long.toString(fixture.technicianId()))
                        .param("overdue", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].vehicleId").value(fixture.vehicleId()))
                .andExpect(jsonPath("$.content[0].assigneeId").value(fixture.technicianId()));

        mockMvc.perform(get("/tickets")
                        .session(session(fixture))
                        .param("overdue", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    @DisplayName("Ticket details include the complete history in chronological order")
    void includesChronologicalTicketHistory() throws Exception {
        Fixture fixture = fixture("ticket-history");
        long ticketId = insertTicket(
                fixture, fixture.vehicleId(), "HIGH", "OPEN", Instant.now().plusSeconds(86_400), null);
        Instant firstAt = Instant.parse("2030-01-01T10:00:00Z");
        Instant secondAt = firstAt.plusSeconds(60);
        insertEvent(fixture, ticketId, "CREATED", null, firstAt);
        insertEvent(fixture, ticketId, "ASSIGNED", fixture.technicianId(), secondAt);

        mockMvc.perform(get("/tickets/{id}", ticketId).session(session(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.id").value(ticketId))
                .andExpect(jsonPath("$.history.length()").value(2))
                .andExpect(jsonPath("$.history[0].eventType").value("CREATED"))
                .andExpect(jsonPath("$.history[1].eventType").value("ASSIGNED"))
                .andExpect(jsonPath("$.history[1].newAssigneeId").value(fixture.technicianId()));
    }

    @Test
    @DisplayName("Ticket details return 404 for another municipality's ticket")
    @Requirement("MT-46")
    void hidesForeignTicketDetails() throws Exception {
        Fixture caller = fixture("ticket-details-caller");
        Fixture owner = fixture("ticket-details-owner");
        long foreignTicketId = insertTicket(
                owner, owner.vehicleId(), "HIGH", "OPEN", Instant.now().plusSeconds(86_400), null);

        mockMvc.perform(get("/tickets/{id}", foreignTicketId).session(session(caller)))
                .andExpect(status().isNotFound());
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
        long vehicleId = insertVehicle(suffix + "-one", municipalityId, typeId, hubId);
        long otherVehicleId = insertVehicle(suffix + "-two", municipalityId, typeId, hubId);
        long operatorId = insertUser(suffix + "-operator", municipalityId, teamId, "FLEET_OPERATOR");
        long technicianId = insertUser(suffix + "-technician", municipalityId, teamId, "FIELD_TECHNICIAN");
        return new Fixture(municipalityId, operatorId, technicianId, vehicleId, otherVehicleId);
    }

    private long insertVehicle(String serial, long municipalityId, long typeId, long hubId) {
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
    }

    private long insertUser(String username, long municipalityId, long teamId, String role) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, role);
    }

    private long insertTicket(
            Fixture fixture, long vehicleId, String severity, String status, Instant deadline, Long assigneeId) {
        return insertTicket(fixture, vehicleId, "brake_failure", severity, status, deadline, assigneeId);
    }

    private long insertTicket(
            Fixture fixture,
            long vehicleId,
            String type,
            String severity,
            String status,
            Instant deadline,
            Long assigneeId) {
        Instant now = Instant.now().minusSeconds(7_200);
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, assignee_id, status, source,
                    started_at, resolved_at, closed_at
                ) values (?, ?, ?, ?, ?, ?, ?, 'MANUAL',
                          case when ? in ('IN_PROGRESS', 'RESOLVED', 'CLOSED') then ? else null end,
                          case when ? in ('RESOLVED', 'CLOSED') then ? else null end,
                          case when ? = 'CLOSED' then ? else null end)
                returning id
                """, Long.class,
                fixture.municipalityId(),
                vehicleId,
                type,
                severity,
                OffsetDateTime.ofInstant(deadline, ZoneOffset.UTC),
                assigneeId,
                status,
                status,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
                status,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
                status,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
    }

    private void insertEvent(
            Fixture fixture, long ticketId, String eventType, Long newAssigneeId, Instant occurredAt) {
        jdbc.update("""
                insert into ticket_event (municipality_id, ticket_id, event_type, actor_id, new_status,
                                          new_assignee_id, occurred_at)
                values (?, ?, ?, ?, ?, ?, ?)
                """, fixture.municipalityId(), ticketId, eventType, fixture.operatorId(),
                eventType.equals("CREATED") ? "OPEN" : null, newAssigneeId,
                OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
    }

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        return session;
    }

    private record Fixture(
            long municipalityId, long operatorId, long technicianId, long vehicleId, long otherVehicleId) {
    }
}
