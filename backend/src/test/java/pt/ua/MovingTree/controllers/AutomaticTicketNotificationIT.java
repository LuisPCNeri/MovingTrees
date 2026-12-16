package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.entities.TelemetryEventEntity;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.repositories.TelemetryEventRepository;
import pt.ua.MovingTree.repositories.VehicleRepository;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.AutomaticMaintenanceTicketService;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
@DisplayName("Automatic maintenance ticket notification integration tests")
class AutomaticTicketNotificationIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private VehicleRepository vehicleRepository;
    @Autowired
    private TelemetryEventRepository telemetryEventRepository;
    @Autowired
    private AutomaticMaintenanceTicketService ticketService;

    @Test
    @DisplayName("Notifies active fleet operators when telemetry creates a maintenance ticket")
    @Requirement("MT-49")
    void notifiesOperatorsWhenAutomaticTicketIsCreated() throws Exception {
        Fixture fixture = fixture();
        Vehicle vehicle = vehicleRepository.findByIdAndMunicipality_IdAndDeletedFalse(
                        fixture.vehicleId(), fixture.municipalityId())
                .orElseThrow();
        Instant eventTime = Instant.now().minusSeconds(1);
        TelemetryEventEntity event = telemetryEventRepository.saveAndFlush(new TelemetryEventEntity(
                vehicle,
                vehicle.getMunicipality(),
                TelemetryEventType.FAULT,
                Map.of("fault_type", "motor_overheat", "severity", "critical"),
                eventTime,
                eventTime.plusMillis(100)));

        var ticket = ticketService.createFromFault(vehicle, event).orElseThrow();

        mockMvc.perform(get("/notifications/maintenance").session(operatorSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ticketId").value(ticket.getId()))
                .andExpect(jsonPath("$[0].type").value("TICKET_CREATED"))
                .andExpect(jsonPath("$[0].message").value(org.hamcrest.Matchers.containsString("motor_overheat")));
    }

    private Fixture fixture() {
        String suffix = "automatic-ticket-" + UUID.randomUUID();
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
                """, Long.class, "MT-EB-" + UUID.randomUUID(), typeId, hubId, municipalityId);
        long operatorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Operator " + suffix, suffix);
        return new Fixture(municipalityId, vehicleId, operatorId);
    }

    private MockHttpSession operatorSession(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        return session;
    }

    private record Fixture(long municipalityId, long vehicleId, long operatorId) {
    }
}
