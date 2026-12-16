package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;
import tools.jackson.databind.ObjectMapper;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
@DisplayName("Ticket photo access integration tests")
class TicketPhotoAccessIT extends PostgresIntegrationTest {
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
    @DisplayName("Prevents a fleet operator from another municipality viewing a report photo")
    @Requirement("MT-47")
    void preventsForeignMunicipalityPhotoAccess() throws Exception {
        Fixture reporter = fixture("photo-owner");
        Fixture foreignOperator = fixture("photo-foreign");
        long ticketId = createReport(reporter, "Broken brake");

        mockMvc.perform(get("/tickets/{id}/photo", ticketId)
                        .session(session(foreignOperator, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Reads the photo bytes stored with a field report")
    void readsStoredPhotoBytes() throws Exception {
        Fixture fixture = fixture("photo-readable");
        long ticketId = createReport(fixture, "Broken brake");

        mockMvc.perform(get("/tickets/{id}/photo", ticketId)
                        .session(session(fixture, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType("image/png"))
                .andExpect(result -> assertArrayEquals(PNG, result.getResponse().getContentAsByteArray()));
    }

    @Test
    @DisplayName("Allows the technician assigned to a ticket to read its photo")
    void allowsAssignedTechnicianPhotoAccess() throws Exception {
        Fixture fixture = fixture("photo-assigned-technician");
        long ticketId = createReport(fixture, "Broken brake");
        jdbc.update("update maintenance_ticket set assignee_id = ? where id = ?", fixture.technicianId(), ticketId);

        mockMvc.perform(get("/tickets/{id}/photo", ticketId)
                        .session(session(fixture, AppUserRole.FIELD_TECHNICIAN)))
                .andExpect(status().isOk())
                .andExpect(MockMvcResultMatchers.content().contentType("image/png"));
    }

    private long createReport(Fixture fixture, String description) throws Exception {
        MvcResult result = submitReport(fixture, description)
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("id").asLong();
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
        long workerId = insertUser(municipalityId, teamId, "FIELD_WORKER", suffix + "-worker");
        long operatorId = insertUser(municipalityId, teamId, "FLEET_OPERATOR", suffix + "-operator");
        long technicianId = insertUser(municipalityId, teamId, "FIELD_TECHNICIAN", suffix + "-technician");
        return new Fixture(municipalityId, vehicleId, workerId, operatorId, technicianId);
    }

    private long insertUser(long municipalityId, long teamId, String role, String username) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, role);
    }

    private MockHttpSession session(Fixture fixture, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, switch (role) {
            case FIELD_WORKER -> fixture.workerId();
            case FLEET_OPERATOR -> fixture.operatorId();
            case FIELD_TECHNICIAN -> fixture.technicianId();
            default -> throw new IllegalArgumentException("Unsupported test role");
        });
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        return session;
    }

    private record Fixture(
            long municipalityId, long vehicleId, long workerId, long operatorId, long technicianId) {
    }
}
