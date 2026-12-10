package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
@DisplayName("Maintenance intervention integration tests")
class MaintenanceInterventionIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Records an intervention in the ticket and vehicle maintenance history")
    @Requirement("MT-48")
    void recordsInterventionInTicketAndVehicleHistory() throws Exception {
        Fixture fixture = fixture("intervention");
        long ticketId = insertTicket(
                fixture.municipalityId(), fixture.vehicleId(), "OPEN", fixture.technicianId());

        mockMvc.perform(post("/tickets/{id}/interventions", ticketId)
                        .session(technicianSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"REPAIR","notes":"Replaced the brake pad"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ticketId").value(ticketId))
                .andExpect(jsonPath("$.vehicleId").value(fixture.vehicleId()))
                .andExpect(jsonPath("$.type").value("REPAIR"))
                .andExpect(jsonPath("$.notes").value("Replaced the brake pad"))
                .andExpect(jsonPath("$.performedById").value(fixture.technicianId()))
                .andExpect(jsonPath("$.performedByName").value(fixture.technicianName()));

        Long interventionId = jdbc.queryForObject("""
                select id
                from maintenance_ticket_intervention
                where ticket_id = ? and vehicle_id = ? and performed_by_id = ?
                """, Long.class, ticketId, fixture.vehicleId(), fixture.technicianId());
        assertEquals("REPAIR", jdbc.queryForObject(
                "select intervention_type from maintenance_ticket_intervention where id = ?",
                String.class, interventionId));
        assertEquals("Replaced the brake pad", jdbc.queryForObject(
                "select notes from maintenance_ticket_intervention where id = ?",
                String.class, interventionId));

        mockMvc.perform(get("/tickets/{id}/interventions", ticketId)
                        .session(operatorSession(fixture))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(interventionId))
                .andExpect(jsonPath("$[0].type").value("REPAIR"))
                .andExpect(jsonPath("$[0].notes").value("Replaced the brake pad"));

        mockMvc.perform(get("/tickets/{id}", ticketId)
                        .session(operatorSession(fixture))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.interventions.length()").value(1))
                .andExpect(jsonPath("$.interventions[0].id").value(interventionId))
                .andExpect(jsonPath("$.interventions[0].type").value("REPAIR"))
                .andExpect(jsonPath("$.interventions[0].notes").value("Replaced the brake pad"));

        mockMvc.perform(get("/vehicles/{id}/maintenance-history", fixture.vehicleId())
                        .session(operatorSession(fixture))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(interventionId))
                .andExpect(jsonPath("$.content[0].ticketId").value(ticketId))
                .andExpect(jsonPath("$.content[0].type").value("REPAIR"))
                .andExpect(jsonPath("$.content[0].performedByName").value(fixture.technicianName()));
    }

    @Test
    @DisplayName("Refuses to list interventions for a foreign ticket")
    void refusesForeignTicket() throws Exception {
        Fixture owner = fixture("intervention-foreign-owner");
        Fixture foreign = fixture("intervention-foreign-caller");
        long ticketId = insertTicket(
                owner.municipalityId(), owner.vehicleId(), "OPEN", owner.technicianId());

        mockMvc.perform(get("/tickets/{id}/interventions", ticketId)
                        .session(operatorSession(foreign))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());

        long unassignedTechnicianId = insertUser(
                "unassigned-" + UUID.randomUUID(),
                owner.municipalityId(),
                owner.teamId(),
                "FIELD_TECHNICIAN");
        mockMvc.perform(get("/tickets/{id}/interventions", ticketId)
                        .session(session(owner, unassignedTechnicianId, AppUserRole.FIELD_TECHNICIAN))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects interventions on closed tickets")
    void rejectsClosedTicket() throws Exception {
        Fixture fixture = fixture("intervention-closed");
        long ticketId = insertTicket(
                fixture.municipalityId(), fixture.vehicleId(), "CLOSED", fixture.technicianId());

        mockMvc.perform(post("/tickets/{id}/interventions", ticketId)
                        .session(technicianSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"INSPECTION"}
                                """))
                .andExpect(status().isConflict());

        assertEquals(0, jdbc.queryForObject(
                "select count(*) from maintenance_ticket_intervention where ticket_id = ?",
                Integer.class, ticketId));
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
                """, Long.class, municipalityId, suffix + "-hub");
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix + "-vehicle", typeId, hubId, municipalityId);
        String technicianName = suffix + "-pedro";
        long technicianId = insertUser(
                technicianName, municipalityId, teamId, "FIELD_TECHNICIAN");
        long operatorId = insertUser(
                suffix + "-olivia", municipalityId, teamId, "FLEET_OPERATOR");
        return new Fixture(municipalityId, teamId, technicianId, technicianName, operatorId, vehicleId);
    }

    private long insertUser(String username, long municipalityId, long teamId, String role) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, role);
    }

    private long insertTicket(long municipalityId, long vehicleId, String status, long assigneeId) {
        Instant now = Instant.now().minusSeconds(7_200);
        OffsetDateTime timestamp = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, assignee_id, status, source,
                    started_at, resolved_at, closed_at
                ) values (?, ?, 'brake_failure', 'HIGH', ?, ?, ?, 'MANUAL',
                          case when ? in ('IN_PROGRESS', 'RESOLVED', 'CLOSED') then ? else null end,
                          case when ? in ('RESOLVED', 'CLOSED') then ? else null end,
                          case when ? = 'CLOSED' then ? else null end)
                returning id
                """, Long.class,
                municipalityId,
                vehicleId,
                OffsetDateTime.ofInstant(Instant.now().plusSeconds(86_400), ZoneOffset.UTC),
                assigneeId,
                status,
                status,
                timestamp,
                status,
                timestamp,
                status,
                timestamp);
    }

    private MockHttpSession technicianSession(Fixture fixture) {
        return session(fixture, fixture.technicianId(), AppUserRole.FIELD_TECHNICIAN);
    }

    private MockHttpSession operatorSession(Fixture fixture) {
        return session(fixture, fixture.operatorId(), AppUserRole.FLEET_OPERATOR);
    }

    private MockHttpSession session(Fixture fixture, long userId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        return session;
    }

    private record Fixture(
            long municipalityId,
            long teamId,
            long technicianId,
            String technicianName,
            long operatorId,
            long vehicleId) {
    }
}
