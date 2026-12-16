package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import tools.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.time.Instant;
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
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
@DisplayName("Maintenance ticket creation integration tests")
class MaintenanceTicketCreationIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Creates an open ticket with its deadline and initial history event")
    @Requirement("MT-46")
    void createsOpenTicketWithDeadlineAndHistory() throws Exception {
        Fixture fixture = fixture("create-ticket");
        Instant before = Instant.now();

        MvcResult result = mockMvc.perform(post("/tickets")
                        .session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.type").value("brake_failure"))
                .andExpect(jsonPath("$.severity").value("HIGH"))
                .andReturn();

        Instant deadline = Instant.parse(
                objectMapper.readTree(result.getResponse().getContentAsString()).path("deadline").asString());
        assertTrue(!deadline.isBefore(before.plus(Duration.ofHours(8))));
        assertTrue(!deadline.isAfter(Instant.now().plus(Duration.ofHours(8))));

        Long ticketId = jdbc.queryForObject(
                "select id from maintenance_ticket where vehicle_id = ?", Long.class, fixture.vehicleId());
        assertEquals("OPEN", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, ticketId));
        assertEquals("MANUAL", jdbc.queryForObject(
                "select source from maintenance_ticket where id = ?", String.class, ticketId));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from ticket_event where ticket_id = ? and event_type = 'CREATED'",
                Integer.class, ticketId));
        assertEquals(fixture.operatorId(), jdbc.queryForObject(
                "select actor_id from ticket_event where ticket_id = ?", Long.class, ticketId));
    }

    @Test
    @DisplayName("Rejects creating a ticket for a vehicle in another municipality")
    @Requirement("MT-46")
    void rejectsVehicleFromAnotherMunicipality() throws Exception {
        Fixture operatorFixture = fixture("operator-municipality");
        Fixture foreignVehicleFixture = fixture("foreign-vehicle");

        mockMvc.perform(post("/tickets")
                        .session(session(operatorFixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(foreignVehicleFixture.vehicleId())))
                .andExpect(status().isNotFound());

        assertEquals(0, jdbc.queryForObject(
                "select count(*) from maintenance_ticket where vehicle_id = ?",
                Integer.class, foreignVehicleFixture.vehicleId()));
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
        long operatorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        return new Fixture(municipalityId, operatorId, vehicleId);
    }

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        return session;
    }

    private String request(long vehicleId) {
        return """
                {"vehicleId":%d,"type":"brake_failure","severity":"HIGH"}
                """.formatted(vehicleId);
    }

    private record Fixture(long municipalityId, long operatorId, long vehicleId) {
    }
}
