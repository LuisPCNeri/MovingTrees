package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.services.telemetry.TelemetryEventProcessor;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
@DisplayName("Automatic maintenance ticket integration tests")
class AutomaticMaintenanceTicketIT extends PostgresIntegrationTest {
    @Autowired
    private TelemetryEventProcessor processor;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private BatteryTelemetryStore batteryTelemetryStore;

    @Test
    @DisplayName("Links repeated faults to one open ticket and creates a ticket for a different fault")
    @Requirement("MT-49")
    void deduplicatesRepeatedFaultsAndSeparatesDifferentFaults() throws Exception {
        Fixture fixture = fixture("deduplicated-faults");
        Instant firstTime = Instant.now().minusSeconds(10);

        assertTrue(processor.accept(fault(fixture, "motor_overheat", "high", firstTime)));
        assertTrue(processor.accept(fault(fixture, "motor_overheat", "critical", firstTime.plusSeconds(1))));
        assertTrue(processor.accept(fault(fixture, "gps_failure", "low", firstTime.plusSeconds(2))));

        List<Long> ticketIds = jdbc.queryForList(
                "select id from maintenance_ticket where vehicle_id = ? order by id",
                Long.class,
                fixture.vehicleId());
        assertEquals(2, ticketIds.size());

        long motorTicketId = jdbc.queryForObject("""
                select id from maintenance_ticket where vehicle_id = ? and type = 'motor_overheat'
                """, Long.class, fixture.vehicleId());
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from maintenance_ticket_telemetry_event where ticket_id = ?
                """, Integer.class, motorTicketId));
        assertEquals("CRITICAL", jdbc.queryForObject(
                "select severity from maintenance_ticket where id = ?", String.class, motorTicketId));

        MvcResult detail = mockMvc.perform(get("/tickets/{id}", motorTicketId)
                        .session(operatorSession(fixture)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode response = objectMapper.readTree(detail.getResponse().getContentAsString());
        assertEquals("TELEMETRY", response.path("ticket").path("source").asString());
        List<JsonNode> linkedEvents = new ArrayList<>();
        for (JsonNode historyEvent : response.path("history")) {
            if (historyEvent.path("eventType").asString().equals("TELEMETRY_LINKED")) {
                linkedEvents.add(historyEvent);
            }
        }
        assertEquals(2, linkedEvents.size());
        assertEquals("FAULT", linkedEvents.getFirst().path("telemetryEventType").asString());
        assertEquals("motor_overheat", linkedEvents.getFirst().path("faultType").asString());
        assertEquals("critical", linkedEvents.getLast().path("faultSeverity").asString());

        MvcResult summaries = mockMvc.perform(get("/tickets").session(operatorSession(fixture)))
                .andExpect(status().isOk())
                .andReturn();
        boolean sourceVisibleInList = false;
        for (JsonNode ticket : objectMapper.readTree(summaries.getResponse().getContentAsString()).path("content")) {
            if (ticket.path("id").asLong() == motorTicketId) {
                assertEquals("TELEMETRY", ticket.path("source").asString());
                sourceVisibleInList = true;
            }
        }
        assertTrue(sourceVisibleInList);
    }

    @Test
    @DisplayName("Creates exactly one ticket when identical fault events arrive simultaneously")
    @Requirement("MT-49")
    void createsExactlyOneTicketForSimultaneousDuplicateEvents() throws Exception {
        Fixture fixture = fixture("concurrent-duplicate-fault");
        TelemetryEvent identicalFault = fault(
                fixture, "brake_failure", "critical", Instant.now().minusSeconds(5));
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Boolean> first = executor.submit(() -> acceptWhenReleased(identicalFault, ready, start));
            Future<Boolean> second = executor.submit(() -> acceptWhenReleased(identicalFault, ready, start));
            assertTrue(ready.await(5, java.util.concurrent.TimeUnit.SECONDS));
            start.countDown();

            int accepted = (first.get(10, java.util.concurrent.TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(10, java.util.concurrent.TimeUnit.SECONDS) ? 1 : 0);

            assertEquals(1, accepted);
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from maintenance_ticket
                    where vehicle_id = ? and type = 'brake_failure' and status <> 'CLOSED'
                    """, Integer.class, fixture.vehicleId()));
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from telemetry_event where vehicle_id = ? and event_type = 'FAULT'
                    """, Integer.class, fixture.vehicleId()));
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from maintenance_ticket_telemetry_event
                    where fault_type = 'brake_failure'
                      and ticket_id in (select id from maintenance_ticket where vehicle_id = ?)
                    """, Integer.class, fixture.vehicleId()));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    @DisplayName("Blocks reservations while an automatic ticket is open and allows them after it is closed")
    @Requirement("MT-49")
    void blocksReservationsUntilAutomaticTicketIsClosed() throws Exception {
        Fixture fixture = fixture("automatic-ticket-blocker");
        batteryTelemetryStore.update(
                fixture.municipalityName(), fixture.serial(), 80.0, Instant.now().minusSeconds(1));
        long ticketId = createFaultTicket(fixture, "brake_failure", "critical", Instant.now().minusSeconds(2));
        Instant start = Instant.now().plusSeconds(7_200).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        String reservationRequest = """
                {"vehicleId":%d,"startAt":"%s","endAt":"%s"}
                """.formatted(fixture.vehicleId(), start, start.plusSeconds(3_600));

        mockMvc.perform(post("/reservations")
                        .session(fieldWorkerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Maintenance rule violated: vehicle has an open maintenance ticket"));

        advanceTicket(fixture, ticketId, "IN_PROGRESS");
        advanceTicket(fixture, ticketId, "RESOLVED");
        advanceTicket(fixture, ticketId, "CLOSED");

        mockMvc.perform(post("/reservations")
                        .session(fieldWorkerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(reservationRequest))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    @DisplayName("Restricts automatic ticket management to operators in the vehicle's municipality")
    @Requirement("MT-49")
    void restrictsTicketManagementToItsMunicipality() throws Exception {
        Fixture owner = fixture("automatic-ticket-owner");
        Fixture foreignOperator = fixture("automatic-ticket-foreign");
        long ticketId = createFaultTicket(owner, "motor_overheat", "critical", Instant.now().minusSeconds(2));

        mockMvc.perform(get("/tickets/{id}", ticketId).session(operatorSession(foreignOperator)))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                        .session(operatorSession(foreignOperator))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                        .session(operatorSession(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IN_PROGRESS"));
    }

    private boolean acceptWhenReleased(
            TelemetryEvent event, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, java.util.concurrent.TimeUnit.SECONDS)) {
            throw new IllegalStateException("Start signal was not released");
        }
        return processor.accept(event);
    }

    private long createFaultTicket(Fixture fixture, String type, String severity, Instant eventTime) {
        assertTrue(processor.accept(fault(fixture, type, severity, eventTime)));
        return jdbc.queryForObject("""
                select id from maintenance_ticket where vehicle_id = ? and type = ?
                """, Long.class, fixture.vehicleId(), type);
    }

    private void advanceTicket(Fixture fixture, long ticketId, String status) throws Exception {
        mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                        .session(operatorSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + status + "\"}"))
                .andExpect(status().isOk());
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
                """, Long.class, "type-" + suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, "hub-" + suffix);
        String serial = "MT-EB-" + UUID.randomUUID();
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
        long operatorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FLEET_OPERATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Operator " + suffix, suffix);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, "Worker " + suffix, suffix + "-worker");
        return new Fixture(municipalityId, suffix, serial, vehicleId, operatorId, workerId);
    }

    private MockHttpSession operatorSession(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.operatorId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        return session;
    }

    private MockHttpSession fieldWorkerSession(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.workerId());
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_WORKER);
        return session;
    }

    private record Fixture(
            long municipalityId,
            String municipalityName,
            String serial,
            long vehicleId,
            long operatorId,
            long workerId) {
    }
}
