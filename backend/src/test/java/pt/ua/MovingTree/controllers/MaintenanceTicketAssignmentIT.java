package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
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
@DisplayName("Maintenance ticket assignment integration tests")
class MaintenanceTicketAssignmentIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Rejects assigning a technician from another municipality")
    @Requirement("MT-46")
    void rejectsTechnicianFromAnotherMunicipality() throws Exception {
        Fixture ticketOwner = fixture("assignment-owner");
        Fixture foreignTechnician = fixture("assignment-foreign-technician");
        long ticketId = insertTicket(ticketOwner, "OPEN");

        mockMvc.perform(patch("/tickets/{id}/assign", ticketId)
                        .session(session(ticketOwner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignRequest(foreignTechnician.technicianId())))
                .andExpect(status().isNotFound());

        assertEquals(0, jdbc.queryForObject("""
                select count(*) from ticket_event where ticket_id = ? and event_type = 'ASSIGNED'
                """, Integer.class, ticketId));
    }

    @Test
    @DisplayName("Rejects assigning a closed ticket")
    @Requirement("MT-46")
    void rejectsAssignmentToClosedTicket() throws Exception {
        Fixture fixture = fixture("assignment-closed");
        long ticketId = insertTicket(fixture, "CLOSED");

        mockMvc.perform(patch("/tickets/{id}/assign", ticketId)
                        .session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignRequest(fixture.technicianId())))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Records ticket assignment in its history")
    @Requirement("MT-46")
    void recordsAssignmentInTicketHistory() throws Exception {
        Fixture fixture = fixture("assignment-history");
        long ticketId = insertTicket(fixture, "OPEN");

        mockMvc.perform(patch("/tickets/{id}/assign", ticketId)
                        .session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(assignRequest(fixture.technicianId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assigneeId").value(fixture.technicianId()));

        assertEquals(fixture.technicianId(), jdbc.queryForObject(
                "select assignee_id from maintenance_ticket where id = ?", Long.class, ticketId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ticket_event
                where ticket_id = ? and event_type = 'ASSIGNED'
                  and actor_id = ? and new_assignee_id = ?
                """, Integer.class, ticketId, fixture.operatorId(), fixture.technicianId()));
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
        long operatorId = insertUser(suffix + "-operator", municipalityId, teamId, "FLEET_OPERATOR");
        long technicianId = insertUser(suffix + "-technician", municipalityId, teamId, "FIELD_TECHNICIAN");
        return new Fixture(municipalityId, operatorId, technicianId, vehicleId);
    }

    private long insertUser(String username, long municipalityId, long teamId, String role) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, role);
    }

    private long insertTicket(Fixture fixture, String status) {
        Instant now = Instant.now().minusSeconds(3_600);
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source,
                    started_at, resolved_at, closed_at
                ) values (?, ?, 'brake_failure', 'HIGH', ?, ?, 'MANUAL',
                          case when ? in ('IN_PROGRESS', 'RESOLVED', 'CLOSED') then ? else null end,
                          case when ? in ('RESOLVED', 'CLOSED') then ? else null end,
                          case when ? = 'CLOSED' then ? else null end)
                returning id
                """, Long.class,
                fixture.municipalityId(),
                fixture.vehicleId(),
                OffsetDateTime.ofInstant(Instant.now().plusSeconds(86_400), ZoneOffset.UTC),
                status,
                status,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
                status,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC),
                status,
                OffsetDateTime.ofInstant(now, ZoneOffset.UTC));
    }

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        return session;
    }

    private String assignRequest(long technicianId) {
        return "{\"technicianId\":%d}".formatted(technicianId);
    }

    private record Fixture(long municipalityId, long operatorId, long technicianId, long vehicleId) {
    }
}
