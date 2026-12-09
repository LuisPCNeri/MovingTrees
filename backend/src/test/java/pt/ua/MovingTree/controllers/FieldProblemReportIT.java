package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000",
    "ticket.photo.storage-dir=target/test-ticket-photos"
})
@DisplayName("Field problem report integration tests")
class FieldProblemReportIT extends PostgresIntegrationTest {
    private static final byte[] PNG = {
        (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0x01, 0x02
    };

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Creates a field report ticket linked to the reporting worker")
    @Requirement("MT-47")
    void createsFieldReportLinkedToReporter() throws Exception {
        Fixture fixture = fixture("report-ticket");

        MvcResult result = submitReport(fixture, "The rear brake is loose")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.source").value("FIELD_REPORT"))
                .andExpect(jsonPath("$.reporterId").value(fixture.workerId()))
                .andExpect(jsonPath("$.reporterName").value(fixture.workerName()))
                .andExpect(jsonPath("$.description").value("The rear brake is loose"))
                .andReturn();

        long ticketId = objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asLong();
        assertEquals(fixture.workerId(), jdbc.queryForObject(
                "select reporter_id from maintenance_ticket where id = ?", Long.class, ticketId));
        assertEquals("FIELD_REPORT", jdbc.queryForObject(
                "select source from maintenance_ticket where id = ?", String.class, ticketId));
        assertEquals(fixture.workerId(), jdbc.queryForObject(
                "select actor_id from ticket_event where ticket_id = ? and event_type = 'CREATED'",
                Long.class, ticketId));
    }

    @Test
    @DisplayName("Shows the field report and reporting worker in the operator ticket queue")
    @Requirement("MT-47")
    void operatorQueueShowsReportAndReporter() throws Exception {
        Fixture fixture = fixture("report-queue");
        MvcResult report = submitReport(fixture, "The front light is broken")
                .andExpect(status().isCreated())
                .andReturn();
        long ticketId = objectMapper.readTree(report.getResponse().getContentAsString()).path("id").asLong();

        MvcResult queue = mockMvc.perform(get("/tickets").session(session(fixture, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode content = objectMapper.readTree(queue.getResponse().getContentAsString()).path("content");
        boolean found = false;
        for (JsonNode ticket : content) {
            if (ticket.path("id").asLong() == ticketId) {
                assertEquals(fixture.workerName(), ticket.path("reporterName").asString());
                assertEquals("The front light is broken", ticket.path("description").asString());
                found = true;
            }
        }
        assertTrue(found);
    }

    private ResultActions submitReport(Fixture fixture, String description) throws Exception {
        return mockMvc.perform(multipart("/tickets/reports")
                .file(new MockMultipartFile("photo", "report.png", "image/png", PNG))
                .param("vehicleId", Long.toString(fixture.vehicleId()))
                .param("description", description)
                .session(session(fixture, AppUserRole.FIELD_WORKER)));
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
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Worker " + suffix, suffix + "@example.test");
        long operatorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Operator " + suffix, suffix + "-operator@example.test");
        return new Fixture(municipalityId, vehicleId, workerId, operatorId, "Worker " + suffix);
    }

    private MockHttpSession session(Fixture fixture, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE,
                role == AppUserRole.FIELD_WORKER ? fixture.workerId() : fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        return session;
    }

    private record Fixture(
            long municipalityId, long vehicleId, long workerId, long operatorId, String workerName) {
    }
}
