package pt.ua.MovingTree.controllers;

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
@DisplayName("Technician ticket query integration tests")
class TechnicianTicketQueryIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Lists only open tickets assigned to the technician in his municipality")
    @Requirement("MT-48")
    void isolatesAssignedOpenTickets() throws Exception {
        Fixture caller = fixture("technician-queue");
        Fixture otherMunicipality = fixture("technician-queue-other");
        long visibleTicketId = insertTicket(
                caller.municipalityId(), caller.vehicleId(), "brake_failure", "HIGH", "OPEN",
                caller.technicianId());
        insertTicket(caller.municipalityId(), caller.vehicleId(), "brake_failure", "HIGH", "CLOSED",
                caller.technicianId());
        insertTicket(caller.municipalityId(), caller.vehicleId(), "motor_overheat", "HIGH", "OPEN",
                caller.otherTechnicianId());
        insertTicket(caller.municipalityId(), caller.vehicleId(), "gps_failure", "HIGH", "OPEN", null);
        insertTicket(
                otherMunicipality.municipalityId(),
                otherMunicipality.vehicleId(),
                "brake_failure",
                "HIGH",
                "OPEN",
                otherMunicipality.technicianId());

        mockMvc.perform(get("/technician/tickets")
                        .session(session(caller))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(visibleTicketId))
                .andExpect(jsonPath("$[0].type").value("brake_failure"))
                .andExpect(jsonPath("$[0].vehicleId").value(caller.vehicleId()))
                .andExpect(jsonPath("$[0].vehicleSerial").value(caller.vehicleSerial()))
                .andExpect(jsonPath("$[0].hubId").value(caller.hubId()))
                .andExpect(jsonPath("$[0].hubName").value(caller.hubName()));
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
        String hubName = suffix + "-hub";
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, hubName);
        String serial = suffix + "-vehicle";
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
        long technicianId = insertUser(suffix + "-pedro", municipalityId, teamId, "FIELD_TECHNICIAN");
        long otherTechnicianId = insertUser(suffix + "-other", municipalityId, teamId, "FIELD_TECHNICIAN");
        return new Fixture(
                municipalityId, teamId, technicianId, otherTechnicianId, vehicleId, serial, hubId, hubName);
    }

    private long insertUser(String username, long municipalityId, long teamId, String role) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, role);
    }

    private long insertTicket(
            long municipalityId,
            long vehicleId,
            String type,
            String severity,
            String status,
            Long assigneeId) {
        Instant now = Instant.now().minusSeconds(7_200);
        OffsetDateTime timestamp = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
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
                municipalityId,
                vehicleId,
                type,
                severity,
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

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.technicianId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_TECHNICIAN);
        return session;
    }

    private record Fixture(
            long municipalityId,
            long teamId,
            long technicianId,
            long otherTechnicianId,
            long vehicleId,
            String vehicleSerial,
            long hubId,
            String hubName) {
    }
}
