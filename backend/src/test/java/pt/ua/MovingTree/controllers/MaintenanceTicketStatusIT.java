package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
@DisplayName("Maintenance ticket status integration tests")
class MaintenanceTicketStatusIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Assigned technician advances a ticket through timestamped states recorded against its vehicle")
    @Requirement("MT-46")
    void advancesStatusesWithTimestampsAndVehicleHistory() throws Exception {
        Fixture fixture = fixture("status-progress");
        long ticketId = insertOpenTicket(fixture);

        mockMvc.perform(advance(ticketId, fixture, fixture.technicianId(), AppUserRole.FIELD_TECHNICIAN, "IN_PROGRESS"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.startedAt").isNotEmpty());
        mockMvc.perform(advance(ticketId, fixture, fixture.technicianId(), AppUserRole.FIELD_TECHNICIAN, "RESOLVED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resolvedAt").isNotEmpty());
        mockMvc.perform(advance(ticketId, fixture, fixture.technicianId(), AppUserRole.FIELD_TECHNICIAN, "CLOSED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedAt").isNotEmpty());

        assertNotNull(jdbc.queryForObject(
                "select started_at from maintenance_ticket where id = ?", OffsetDateTime.class, ticketId));
        assertNotNull(jdbc.queryForObject(
                "select resolved_at from maintenance_ticket where id = ?", OffsetDateTime.class, ticketId));
        assertNotNull(jdbc.queryForObject(
                "select closed_at from maintenance_ticket where id = ?", OffsetDateTime.class, ticketId));
        assertEquals(3, jdbc.queryForObject("""
                select count(*) from ticket_event event
                join maintenance_ticket ticket on ticket.id = event.ticket_id
                where ticket.id = ? and ticket.vehicle_id = ? and event.event_type = 'STATUS_CHANGED'
                """, Integer.class, ticketId, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Closing the last blocker restores vehicle availability and the operator sees the closure")
    @Requirement("MT-48")
    void closingLastBlockerRestoresAvailability() throws Exception {
        Fixture fixture = fixture("status-close-restore");
        jdbc.update("update vehicle set status = 'MAINTENANCE', battery_percent = 80 where id = ?",
                fixture.vehicleId());
        long ticketId = insertOpenTicket(fixture);
        closeTicket(ticketId, fixture);

        assertEquals("CLOSED", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, ticketId));
        assertNotNull(jdbc.queryForObject(
                "select closed_at from maintenance_ticket where id = ?", OffsetDateTime.class, ticketId));
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertEquals("Maintenance ticket closed", jdbc.queryForObject("""
                select reason from vehicle_status_event
                where vehicle_id = ? and from_status = 'MAINTENANCE' and to_status = 'AVAILABLE'
                """, String.class, fixture.vehicleId()));

        mockMvc.perform(get("/tickets/{id}", ticketId)
                        .session(session(fixture, fixture.operatorId(), AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.status").value("CLOSED"));
    }

    @Test
    @DisplayName("Closing a ticket keeps the vehicle in maintenance when another ticket remains open")
    @Requirement("MT-48")
    void closingTicketWithAnotherOpenTicketKeepsVehicleInMaintenance() throws Exception {
        Fixture fixture = fixture("status-close-blocked");
        jdbc.update("update vehicle set status = 'MAINTENANCE', battery_percent = 80 where id = ?",
                fixture.vehicleId());
        long closedTicketId = insertOpenTicket(fixture);
        long remainingTicketId = insertOpenTicket(fixture, "battery_failure");

        closeTicket(closedTicketId, fixture);

        assertEquals("CLOSED", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, closedTicketId));
        assertEquals("OPEN", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, remainingTicketId));
        assertEquals("MAINTENANCE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from vehicle_status_event
                where vehicle_id = ? and from_status = 'MAINTENANCE' and to_status = 'AVAILABLE'
                """, Integer.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Rejects skipping directly from open to closed")
    @Requirement("MT-46")
    void rejectsInvalidStatusTransition() throws Exception {
        Fixture fixture = fixture("status-invalid");
        long ticketId = insertOpenTicket(fixture);

        mockMvc.perform(advance(ticketId, fixture, fixture.operatorId(), AppUserRole.FLEET_OPERATOR, "CLOSED"))
                .andExpect(status().isConflict());

        assertEquals("OPEN", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, ticketId));
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from ticket_event where ticket_id = ?", Integer.class, ticketId));
    }

    @Test
    @DisplayName("Rejects status changes from a technician not assigned to the ticket")
    void rejectsUnassignedTechnician() throws Exception {
        Fixture fixture = fixture("status-unassigned");
        long ticketId = insertOpenTicket(fixture);
        long otherTechnicianId = insertUser(
                fixture.municipalityId(), fixture.teamId(), "FIELD_TECHNICIAN", "unassigned-" + UUID.randomUUID());

        mockMvc.perform(advance(ticketId, fixture, otherTechnicianId, AppUserRole.FIELD_TECHNICIAN, "IN_PROGRESS"))
                .andExpect(status().isForbidden());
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
        long operatorId = insertUser(municipalityId, teamId, "FLEET_OPERATOR", suffix + "-operator");
        long technicianId = insertUser(municipalityId, teamId, "FIELD_TECHNICIAN", suffix + "-technician");
        return new Fixture(municipalityId, teamId, operatorId, technicianId, vehicleId);
    }

    private long insertUser(long municipalityId, long teamId, String role, String username) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, role);
    }

    private void closeTicket(long ticketId, Fixture fixture) throws Exception {
        for (String status : new String[] {"IN_PROGRESS", "RESOLVED", "CLOSED"}) {
            mockMvc.perform(advance(ticketId, fixture, fixture.technicianId(), AppUserRole.FIELD_TECHNICIAN, status))
                    .andExpect(status().isOk());
        }
    }

    private long insertOpenTicket(Fixture fixture) {
        return insertOpenTicket(fixture, "brake_failure");
    }

    private long insertOpenTicket(Fixture fixture, String type) {
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, assignee_id, status, source
                ) values (?, ?, ?, 'HIGH', ?, ?, 'OPEN', 'MANUAL') returning id
                """, Long.class, fixture.municipalityId(), fixture.vehicleId(), type,
                OffsetDateTime.ofInstant(Instant.now().plusSeconds(86_400), ZoneOffset.UTC), fixture.technicianId());
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder advance(
            long ticketId, Fixture fixture, long userId, AppUserRole role, String nextStatus) {
        return patch("/tickets/{id}/status", ticketId)
                .session(session(fixture, userId, role))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"%s\"}".formatted(nextStatus));
    }

    private MockHttpSession session(Fixture fixture, long userId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        return session;
    }

    private record Fixture(
            long municipalityId, long teamId, long operatorId, long technicianId, long vehicleId) {
    }

}
