package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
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
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.telemetry.TelemetryEventProcessor;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "reservation.scheduler.fixed-delay-ms=3600000")
@DisplayName("Availability blocking integration tests")
class AvailabilityBlockingIT extends PostgresIntegrationTest {
    @Autowired
    private TelemetryEventProcessor processor;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Battery telemetry blocks browse and reservation, and recovery is recorded")
    @Requirement("MT-45")
    void batteryTelemetryBlocksAndRecoversAvailability() throws Exception {
        Fixture fixture = fixture("availability-battery");
        Instant firstEventTime = Instant.now().minusSeconds(10).truncatedTo(ChronoUnit.MICROS);

        assertTrue(processor.accept(battery(fixture, 18.0, firstEventTime)));
        assertEquals(true, pendingMaintenance(fixture.vehicleId()));
        assertAvailabilityTransition(fixture.vehicleId(), "AVAILABLE", "UNAVAILABLE");

        mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.hubId())
                        .session(fieldWorkerSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        Instant reservationStart = Instant.now().plusSeconds(7_200).truncatedTo(ChronoUnit.SECONDS);
        mockMvc.perform(post("/reservations")
                        .session(fieldWorkerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(fixture.vehicleId(), reservationStart)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Minimum battery rule violated: battery is below 25%"));

        assertTrue(processor.accept(battery(fixture, 60.0, firstEventTime.plusSeconds(5))));
        assertEquals(false, pendingMaintenance(fixture.vehicleId()));
        assertAvailabilityTransition(fixture.vehicleId(), "UNAVAILABLE", "AVAILABLE");

        mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.hubId())
                        .session(fieldWorkerSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value(fixture.serial()));

        mockMvc.perform(post("/reservations")
                        .session(fieldWorkerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(fixture.vehicleId(), reservationStart)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        List<Map<String, Object>> history = availabilityHistory(fixture.vehicleId());
        assertEquals(List.of("UNAVAILABLE", "AVAILABLE"),
                history.stream().map(event -> event.get("to_status")).toList());
        assertTrue(history.getFirst().get("reason").toString().contains("insufficient battery"));
        assertEquals("Telemetry BATTERY", history.getLast().get("reason"));
    }

    @Test
    @DisplayName("Fault telemetry blocks reservations until the maintenance ticket is closed")
    @Requirement("MT-45")
    void faultTelemetryBlocksUntilMaintenanceCloses() throws Exception {
        Fixture fixture = fixture("availability-fault");
        Instant firstEventTime = Instant.now().minusSeconds(20).truncatedTo(ChronoUnit.MICROS);
        assertTrue(processor.accept(battery(fixture, 80.0, firstEventTime)));
        assertTrue(processor.accept(fault(fixture, "brake_failure", "critical", firstEventTime.plusSeconds(5))));

        assertEquals(true, pendingMaintenance(fixture.vehicleId()));
        assertEquals("brake_failure", jdbc.queryForObject(
                "select last_fault_type from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertAvailabilityTransition(fixture.vehicleId(), "AVAILABLE", "UNAVAILABLE");
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from notification
                where recipient_id = ? and notification_type = 'VEHICLE_FAULT'
                """, Integer.class, fixture.operatorId()));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.hubId())
                        .session(fieldWorkerSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        Instant reservationStart = Instant.now().plusSeconds(7_200).truncatedTo(ChronoUnit.SECONDS);
        mockMvc.perform(post("/reservations")
                        .session(fieldWorkerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(fixture.vehicleId(), reservationStart)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Maintenance rule violated: vehicle has an open maintenance ticket"));

        long ticketId = jdbc.queryForObject("""
                select id from maintenance_ticket where vehicle_id = ? and status <> 'CLOSED'
                """, Long.class, fixture.vehicleId());
        advanceTicket(fixture, ticketId, "IN_PROGRESS");
        advanceTicket(fixture, ticketId, "RESOLVED");
        advanceTicket(fixture, ticketId, "CLOSED");

        assertEquals(false, pendingMaintenance(fixture.vehicleId()));
        assertNull(jdbc.queryForObject(
                "select last_fault_type from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertAvailabilityTransition(fixture.vehicleId(), "UNAVAILABLE", "AVAILABLE");
        List<Map<String, Object>> history = availabilityHistory(fixture.vehicleId());
        assertTrue(history.getFirst().get("reason").toString().contains("active fault"));
        assertTrue(history.getFirst().get("reason").toString().contains("open maintenance ticket"));
        assertEquals("Maintenance ticket closed", history.getLast().get("reason"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.hubId())
                        .session(fieldWorkerSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value(fixture.serial()));

        mockMvc.perform(post("/reservations")
                        .session(fieldWorkerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest(fixture.vehicleId(), reservationStart)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("Availability log endpoint matches the automatic block and recovery events")
    @Requirement("MT-45")
    void availabilityLogMatchesAutomaticBlockAndRecoveryEvents() throws Exception {
        Fixture fixture = fixture("availability-log-events");
        Instant eventTime = Instant.now().minusSeconds(10).truncatedTo(ChronoUnit.MICROS);
        assertTrue(processor.accept(battery(fixture, 18.0, eventTime)));
        assertTrue(processor.accept(battery(fixture, 60.0, eventTime.plusSeconds(5))));

        List<Map<String, Object>> events = availabilityHistory(fixture.vehicleId());
        assertEquals(2, events.size());
        mockMvc.perform(get("/vehicles/{id}/availability-log", fixture.vehicleId())
                        .session(operatorSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(events.size()))
                .andExpect(jsonPath("$.content.length()").value(events.size()))
                .andExpect(jsonPath("$.content[0].fromStatus").value(events.getFirst().get("from_status")))
                .andExpect(jsonPath("$.content[0].toStatus").value(events.getFirst().get("to_status")))
                .andExpect(jsonPath("$.content[0].reason").value(events.getFirst().get("reason")))
                .andExpect(jsonPath("$.content[0].occurredAt").isString())
                .andExpect(jsonPath("$.content[1].fromStatus").value(events.getLast().get("from_status")))
                .andExpect(jsonPath("$.content[1].toStatus").value(events.getLast().get("to_status")))
                .andExpect(jsonPath("$.content[1].reason").value(events.getLast().get("reason")))
                .andExpect(jsonPath("$.content[1].occurredAt").isString());
    }

    private TelemetryEvent battery(Fixture fixture, double level, Instant eventTime) {
        return new TelemetryEvent(
                fixture.municipalityName(),
                fixture.serial(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", level),
                eventTime,
                eventTime.plusMillis(100));
    }

    private TelemetryEvent fault(Fixture fixture, String type, String severity, Instant eventTime) {
        return new TelemetryEvent(
                fixture.municipalityName(),
                fixture.serial(),
                TelemetryEventType.FAULT,
                Map.of("fault_type", type, "severity", severity),
                eventTime,
                eventTime.plusMillis(100));
    }

    private boolean pendingMaintenance(long vehicleId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select pending_maintenance from vehicle where id = ?", Boolean.class, vehicleId));
    }

    private void assertAvailabilityTransition(long vehicleId, String from, String to) {
        Map<String, Object> latest = availabilityHistory(vehicleId).getLast();
        assertEquals(from, latest.get("from_status"));
        assertEquals(to, latest.get("to_status"));
    }

    private List<Map<String, Object>> availabilityHistory(long vehicleId) {
        return jdbc.queryForList("""
                select from_status, to_status, reason from availability_event
                where vehicle_id = ? order by occurred_at, id
                """, vehicleId);
    }

    private void advanceTicket(Fixture fixture, long ticketId, String target) throws Exception {
        mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                        .session(operatorSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + target + "\"}"))
                .andExpect(status().isOk());
    }

    private String reservationRequest(long vehicleId, Instant start) {
        return """
                {"vehicleId":%d,"startAt":"%s","endAt":"%s"}
                """.formatted(vehicleId, start, start.plusSeconds(3_600));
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
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, "type-" + suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, "hub-" + suffix);
        String serial = "MT-AV-" + UUID.randomUUID();
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
        long operatorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Operator " + suffix, suffix + "-operator");
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Worker " + suffix, suffix + "-worker");
        return new Fixture(municipalityId, suffix, serial, hubId, vehicleId, operatorId, workerId);
    }

    private MockHttpSession fieldWorkerSession(Fixture fixture) {
        return session(fixture.municipalityId(), fixture.workerId(), AppUserRole.FIELD_WORKER);
    }

    private MockHttpSession operatorSession(Fixture fixture) {
        return session(fixture.municipalityId(), fixture.operatorId(), AppUserRole.FLEET_OPERATOR);
    }

    private MockHttpSession session(long municipalityId, long userId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        return session;
    }

    private record Fixture(
            long municipalityId,
            String municipalityName,
            String serial,
            long hubId,
            long vehicleId,
            long operatorId,
            long workerId) {
    }
}
