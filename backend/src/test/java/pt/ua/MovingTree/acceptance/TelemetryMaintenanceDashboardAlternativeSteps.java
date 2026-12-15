package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.services.MaintenanceDeadlineMonitor;
import pt.ua.MovingTree.services.MunicipalServiceHealthMonitor;
import pt.ua.MovingTree.services.telemetry.TelemetryEventProcessor;
import pt.ua.MovingTree.support.DashboardTestFixtures;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Additional acceptance flows kept separate from the original user-story glue.
 * All fixtures are uniquely named per scenario and each step phrase is specific
 * to this feature so it cannot collide with the existing bindings.
 */
public class TelemetryMaintenanceDashboardAlternativeSteps {
    private static final Instant REPORT_FROM = Instant.parse("2026-04-01T00:00:00Z");
    private static final Instant REPORT_TO = Instant.parse("2026-04-02T00:00:00Z");

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TelemetryEventProcessor telemetryProcessor;
    @Autowired private BatteryTelemetryStore batteryStore;
    @Autowired private MaintenanceDeadlineMonitor deadlineMonitor;
    @Autowired private MunicipalServiceHealthMonitor healthMonitor;
    @Autowired private MunicipalTechnicalDataRepository technicalDataRepository;
    @Autowired private ObjectMapper objectMapper;

    private AcceptanceFixture municipality;
    private AcceptanceFixture otherMunicipality;
    private MvcResult primary;
    private MvcResult secondary;
    private long ticketId;
    private long secondaryTicketId;
    private long extraVehicleId;
    private long secondExtraVehicleId;
    private String extraVehicleSerial;
    private String secondExtraVehicleSerial;
    private long extraTechnicianId;
    private long firstReservationId;
    private long secondReservationId;
    private MvcResult deniedConfiguration;
    private MvcResult distributionResult;
    private MvcResult lowBatteryReservation;
    private MvcResult resultAfterClosure;
    private MvcResult foreignAlertAttempt;
    private long localAlertId;
    private long selectedDashboardHubId;
    private long secondDashboardHubId;
    private boolean telemetryAccepted;
    private boolean blockedAfterBatteryRecovery;
    private boolean availableAfterTicketClose;
    private MvcResult reservationWhileRestricted;

    @Given("a pair of isolated municipalities is provisioned for a telemetry ownership check")
    public void prepareTelemetryOwnershipPair() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
    }

    @When("a battery message uses the owner's serial with the other municipality identifier")
    public void submitCrossMunicipalityBatteryMessage() {
        telemetryAccepted = telemetryProcessor.accept(new TelemetryEvent(
                otherMunicipality.municipalityName(),
                municipality.vehicleSerial(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", 42.0),
                Instant.now().minusSeconds(1),
                Instant.now()));
    }

    @Then("the owner vehicle and telemetry history remain untouched")
    public void crossMunicipalityTelemetryHasNoSideEffects() {
        assertFalse(telemetryAccepted);
        assertEquals(80.0, jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, municipality.vehicleId()), 0.001);
        assertEquals(80.0, jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, otherMunicipality.vehicleId()), 0.001);
        assertEquals(0, telemetryCount(municipality.vehicleId()));
        assertEquals(0, telemetryCount(otherMunicipality.vehicleId()));
    }

    @Given("a single municipality fleet is provisioned for a deterministic live read")
    public void prepareLiveFleetRead() {
        resetState();
        municipality = fixture();
    }

    @When("the processor accepts a newer battery reading before the live list is fetched")
    public void processBatteryThenFetchLiveFleet() throws Exception {
        assertTrue(processBattery(municipality, 42.0, Instant.now().minusSeconds(1)));
        primary = mockMvc.perform(get("/fleet/live").session(municipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("the live list contains the just-processed battery value for that serial")
    public void liveFleetReflectsLatestBattery() throws Exception {
        JsonNode rows = json(primary);
        assertEquals(1, rows.size());
        assertEquals(municipality.vehicleSerial(), rows.get(0).path("uniqueSerial").asString());
        assertEquals(42.0, rows.get(0).path("batteryPercent").asDouble(), 0.001);
        assertEquals(1, telemetryCount(municipality.vehicleId()));
    }

    @Given("a repair-restricted fleet is ready for fault recovery coverage")
    public void prepareFaultRecoveryFleet() {
        resetState();
        municipality = fixture();
    }

    @When("fault telemetry and then healthy battery telemetry arrive before repair closure")
    public void faultThenBatteryRecoveryBeforeClosure() throws Exception {
        Instant eventTime = Instant.now().minusSeconds(5);
        assertTrue(processFault(municipality, "brake_failure", "critical", eventTime));
        ticketId = findTicket(municipality.vehicleId(), "brake_failure");
        assertTrue(processBattery(municipality, 80.0, eventTime.plusSeconds(1)));
        blockedAfterBatteryRecovery = pendingMaintenance(municipality.vehicleId());
        reservationWhileRestricted = mockMvc.perform(post("/reservations/immediate")
                        .session(municipality.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + municipality.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        primary = mockMvc.perform(get("/notifications/maintenance").session(municipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();

        assertTicketStatus(ticketId, "IN_PROGRESS", municipality.operatorSession());
        assertTicketStatus(ticketId, "RESOLVED", municipality.operatorSession());
        assertTicketStatus(ticketId, "CLOSED", municipality.operatorSession());
    }

    @Then("the operator is notified and maintenance keeps availability blocked until closure")
    public void faultRecoveryRespectsRemainingMaintenanceRestriction() throws Exception {
        JsonNode notifications = json(primary);
        assertTrue(containsNotification(notifications, ticketId, "TICKET_CREATED"));
        assertTrue(blockedAfterBatteryRecovery);
        assertEquals(422, reservationWhileRestricted.getResponse().getStatus());
        assertTrue(json(reservationWhileRestricted).path("fieldErrors").path("reason").asString()
                .contains("open maintenance ticket"));
        assertEquals("CLOSED", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, ticketId));
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, municipality.vehicleId()));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
                "select pending_maintenance from vehicle where id = ?", Boolean.class, municipality.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from availability_event where vehicle_id = ?
                  and to_status = 'UNAVAILABLE'
                """, Integer.class, municipality.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from availability_event where vehicle_id = ?
                  and to_status = 'AVAILABLE'
                """, Integer.class, municipality.vehicleId()));
    }

    @Given("two municipalities have distinct booking battery thresholds configured")
    public void prepareMunicipalBatteryRules() throws Exception {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        updateRules(municipality, 120, 25, 0, 10, "0.00", "[]");
        updateRules(otherMunicipality, 120, 50, 0, 10, "0.00", "[]");
    }

    @When("both fleets receive the same battery reading above only the lower threshold")
    public void applySameBatteryToDifferentMunicipalities() {
        Instant eventTime = Instant.now().minusSeconds(4);
        assertTrue(processBattery(municipality, 40.0, eventTime));
        assertTrue(processBattery(otherMunicipality, 40.0, eventTime.plusSeconds(1)));
    }

    @Then("only the fleet under its own higher floor is blocked")
    public void verifyMunicipalBatteryThresholds() {
        assertEquals(Boolean.FALSE, pendingMaintenance(municipality.vehicleId()));
        assertEquals(Boolean.TRUE, pendingMaintenance(otherMunicipality.vehicleId()));
        assertEquals(0, availabilityCount(municipality.vehicleId(), "UNAVAILABLE"));
        assertEquals(1, availabilityCount(otherMunicipality.vehicleId(), "UNAVAILABLE"));
    }

    @Given("a fleet operator and technician are ready for a high severity ticket workflow")
    public void prepareTicketLifecycle() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
    }

    @When("a high severity ticket is assigned advanced through every state and inspected")
    public void createAssignAndCloseHighSeverityTicket() throws Exception {
        Instant before = Instant.now();
        primary = mockMvc.perform(post("/tickets")
                        .session(municipality.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":%d,"type":"brake_failure","severity":"HIGH"}
                                """.formatted(municipality.vehicleId())))
                .andExpect(status().isCreated())
                .andReturn();
        ticketId = json(primary).path("id").asLong();
        assertEquals("OPEN", json(primary).path("status").asString());
        assertTrue(Instant.parse(json(primary).path("deadline").asString())
                .isAfter(before.plus(Duration.ofHours(7))));
        assertTrue(Instant.parse(json(primary).path("deadline").asString())
                .isBefore(Instant.now().plus(Duration.ofHours(9))));

        mockMvc.perform(patch("/tickets/{id}/assign", ticketId)
                        .session(municipality.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":" + municipality.technicianId() + "}"))
                .andExpect(status().isOk());
        for (String nextStatus : new String[] {"IN_PROGRESS", "RESOLVED", "CLOSED"}) {
            primary = mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                            .session(municipality.technicianSession())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"" + nextStatus + "\"}"))
                    .andExpect(status().isOk())
                    .andReturn();
        }
        primary = mockMvc.perform(get("/tickets/{id}", ticketId)
                        .session(municipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
        secondary = mockMvc.perform(get("/tickets/{id}", ticketId)
                        .session(otherMunicipality.operatorSession()))
                .andExpect(status().isNotFound())
                .andReturn();
    }

    @Then("the deadline and transition history are persisted for the owning vehicle")
    public void verifyTicketLifecycleTimestampsAndScope() throws Exception {
        JsonNode details = json(primary);
        JsonNode ticket = details.path("ticket");
        assertEquals("CLOSED", ticket.path("status").asString());
        assertEquals("HIGH", ticket.path("severity").asString());
        assertEquals(municipality.technicianId(), ticket.path("assigneeId").asLong());
        assertTrue(ticket.path("startedAt").isString());
        assertTrue(ticket.path("resolvedAt").isString());
        assertTrue(ticket.path("closedAt").isString());
        assertEquals(3, jdbc.queryForObject("""
                select count(*) from ticket_event event
                join maintenance_ticket ticket on ticket.id = event.ticket_id
                where ticket.id = ? and ticket.vehicle_id = ? and event.event_type = 'STATUS_CHANGED'
                """, Integer.class, ticketId, municipality.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from maintenance_ticket
                where id = ? and municipality_id = ?
                """, Integer.class, ticketId, municipality.municipalityId()));
        assertEquals(404, secondary.getResponse().getStatus());
        assertTrue(details.path("history").size() >= 4);
        for (JsonNode event : details.path("history")) {
            assertTrue(event.path("occurredAt").isString());
        }
    }

    @Given("two municipalities each have an open ticket approaching its repair deadline")
    public void prepareDeadlineNotifications() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        Instant deadline = Instant.now().plus(Duration.ofHours(12));
        ticketId = insertTicket(municipality, "brake_failure", "HIGH", deadline, null);
        secondaryTicketId = insertTicket(otherMunicipality, "gps_failure", "MEDIUM", deadline, null);
    }

    @When("the deadline checker is invoked once for both ticket owners")
    public void runDeadlineCheckerDirectly() throws Exception {
        deadlineMonitor.notifyDeadlineRisks(Instant.now());
        primary = mockMvc.perform(get("/notifications/maintenance").session(municipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
        secondary = mockMvc.perform(get("/notifications/maintenance").session(otherMunicipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("only the matching municipal operator receives the deadline notification")
    public void verifyTenantScopedDeadlineNotification() throws Exception {
        JsonNode localNotifications = json(primary);
        JsonNode foreignNotifications = json(secondary);
        assertTrue(containsNotification(localNotifications, ticketId, "APPROACHING"));
        assertFalse(containsNotification(localNotifications, secondaryTicketId, "APPROACHING"));
        assertTrue(containsNotification(foreignNotifications, secondaryTicketId, "APPROACHING"));
        assertFalse(containsNotification(foreignNotifications, ticketId, "APPROACHING"));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from maintenance_deadline_notification
                where ticket_id = ? and recipient_id = ?
                """, Integer.class, ticketId, municipality.operatorId()));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from maintenance_deadline_notification
                where ticket_id = ? and recipient_id = ?
                """, Integer.class, ticketId, otherMunicipality.operatorId()));
    }

    @Given("a field worker has a local vehicle and a second municipality vehicle")
    public void prepareFieldReportBoundary() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
    }

    @When("the worker submits an incomplete report and then targets the foreign vehicle")
    public void submitIncompleteAndForeignReports() throws Exception {
        primary = mockMvc.perform(multipart("/tickets/reports")
                        .session(municipality.workerSession())
                        .param("vehicleId", Long.toString(municipality.vehicleId())))
                .andExpect(status().isBadRequest())
                .andReturn();
        secondary = mockMvc.perform(multipart("/tickets/reports")
                        .session(municipality.workerSession())
                        .param("vehicleId", Long.toString(otherMunicipality.vehicleId()))
                        .param("description", "A foreign vehicle has a damaged brake"))
                .andExpect(status().isNotFound())
                .andReturn();
    }

    @Then("both reports are rejected with no maintenance ticket created")
    public void verifyFieldReportRejections() throws Exception {
        assertEquals(400, primary.getResponse().getStatus());
        assertTrue(json(primary).path("fieldErrors").has("description"));
        assertEquals(404, secondary.getResponse().getStatus());
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from maintenance_ticket where municipality_id in (?, ?)",
                Integer.class, municipality.municipalityId(), otherMunicipality.municipalityId()));
    }

    @Given("a technician has assigned work alongside unrelated municipal tickets")
    public void prepareTechnicianQueueFixtures() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        long colleagueId = insertUser(
                municipality, "queue-colleague-" + UUID.randomUUID(), "FIELD_TECHNICIAN");
        extraTechnicianId = insertUser(
                municipality, "queue-empty-" + UUID.randomUUID(), "FIELD_TECHNICIAN");
        ticketId = insertTicket(
                municipality, "brake_failure", "HIGH", Instant.now().plusSeconds(86_400), municipality.technicianId());
        secondaryTicketId = insertTicket(
                municipality, "motor_overheat", "CRITICAL", Instant.now().plusSeconds(172_800),
                municipality.technicianId());
        insertTicket(municipality, "gps_failure", "LOW", Instant.now().plusSeconds(259_200), colleagueId);
        insertTicket(otherMunicipality, "battery_failure", "CRITICAL", Instant.now().plusSeconds(3_600),
                otherMunicipality.technicianId());
    }

    @When("the technician opens the assigned queue and a colleague opens an empty queue")
    public void readAssignedAndEmptyTechnicianQueues() throws Exception {
        primary = mockMvc.perform(get("/technician/tickets").session(municipality.technicianSession()))
                .andExpect(status().isOk())
                .andReturn();
        secondary = mockMvc.perform(get("/technician/tickets")
                        .session(session(municipality, extraTechnicianId, AppUserRole.FIELD_TECHNICIAN)))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("each queue contains only that technician's work in urgency order")
    public void verifyAssignedAndEmptyQueues() throws Exception {
        JsonNode assigned = json(primary);
        JsonNode empty = json(secondary);
        assertEquals(2, assigned.size());
        assertEquals(secondaryTicketId, assigned.get(0).path("id").asLong());
        assertEquals("CRITICAL", assigned.get(0).path("severity").asString());
        assertEquals(municipality.vehicleSerial(), assigned.get(0).path("vehicleSerial").asString());
        assertEquals(municipality.originHubId(), assigned.get(0).path("hubId").asLong());
        assertEquals(ticketId, assigned.get(1).path("id").asLong());
        assertEquals(0, empty.size());
        assertFalse(assigned.toString().contains(otherMunicipality.vehicleSerial()));
    }

    @Given("an assigned repair is the only restriction on a vehicle")
    public void prepareSingleRepairRestriction() throws Exception {
        resetState();
        municipality = fixture();
        batteryStore.update(municipality.municipalityName(), municipality.vehicleSerial(), 80.0, Instant.now());
        jdbc.update("""
                update vehicle set status = 'MAINTENANCE', pending_maintenance = true
                where id = ?
                """, municipality.vehicleId());
        primary = mockMvc.perform(post("/tickets")
                        .session(municipality.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":%d,"type":"brake_failure","severity":"HIGH"}
                                """.formatted(municipality.vehicleId())))
                .andExpect(status().isCreated())
                .andReturn();
        ticketId = json(primary).path("id").asLong();
        mockMvc.perform(patch("/tickets/{id}/assign", ticketId)
                        .session(municipality.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":" + municipality.technicianId() + "}"))
                .andExpect(status().isOk());
    }

    @When("the technician inspects repairs and closes the ticket")
    public void recordAndCloseTechnicianRepair() throws Exception {
        mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                        .session(municipality.technicianSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk());
        primary = mockMvc.perform(post("/tickets/{id}/interventions", ticketId)
                        .session(municipality.technicianSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"INSPECTION","notes":"Inspected and replaced the front brake"}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        for (String status : new String[] {"RESOLVED", "CLOSED"}) {
            mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                            .session(municipality.technicianSession())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"" + status + "\"}"))
                    .andExpect(status().isOk());
        }
        secondary = mockMvc.perform(get("/tickets/{id}", ticketId)
                        .session(municipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
        extraVehicleId = municipality.vehicleId();
    }

    @Then("the intervention is in maintenance history and the operator sees an available vehicle")
    public void verifyRepairHistoryAndAvailability() throws Exception {
        JsonNode intervention = json(primary);
        JsonNode details = json(secondary);
        assertEquals(ticketId, intervention.path("ticketId").asLong());
        assertEquals("INSPECTION", intervention.path("type").asString());
        assertEquals("CLOSED", details.path("ticket").path("status").asString());
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, extraVehicleId));
        assertEquals(Boolean.FALSE, jdbc.queryForObject(
                "select pending_maintenance from vehicle where id = ?", Boolean.class, extraVehicleId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from maintenance_ticket_intervention
                where ticket_id = ? and vehicle_id = ? and intervention_type = 'INSPECTION'
                """, Integer.class, ticketId, extraVehicleId));
        MvcResult history = mockMvc.perform(get("/vehicles/{id}/maintenance-history", extraVehicleId)
                        .session(municipality.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(1, json(history).path("content").size());
        assertEquals(ticketId, json(history).path("content").get(0).path("ticketId").asLong());
    }

    @Given("a healthy fleet vehicle has no open telemetry fault ticket")
    public void prepareAutomaticFaultReservation() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        batteryStore.update(municipality.municipalityName(), municipality.vehicleSerial(), 80.0, Instant.now());
    }

    @When("a critical fault arrives and its ticket is closed after a reservation attempt")
    public void createFaultBlockReservationAndClose() throws Exception {
        Instant eventTime = Instant.now().minusSeconds(10);
        assertTrue(processBattery(municipality, 80.0, eventTime));
        assertTrue(processFault(municipality, "motor_overheat", "critical", eventTime.plusSeconds(1)));
        ticketId = findTicket(municipality.vehicleId(), "motor_overheat");
        primary = mockMvc.perform(post("/reservations/immediate")
                        .session(municipality.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + municipality.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        secondary = mockMvc.perform(get("/tickets/{id}", ticketId)
                        .session(otherMunicipality.operatorSession()))
                .andExpect(status().isNotFound())
                .andReturn();
        for (String status : new String[] {"IN_PROGRESS", "RESOLVED", "CLOSED"}) {
            mockMvc.perform(patch("/tickets/{id}/status", ticketId)
                            .session(municipality.operatorSession())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"status\":\"" + status + "\"}"))
                    .andExpect(status().isOk());
        }
        availableAfterTicketClose = "AVAILABLE".equals(jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, municipality.vehicleId()));
        batteryStore.update(municipality.municipalityName(), municipality.vehicleSerial(), 80.0, Instant.now());
        resultAfterClosure = mockMvc.perform(post("/reservations/immediate")
                        .session(municipality.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + municipality.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isCreated())
                .andReturn();
    }

    @Then("the reservation is blocked until closure and the ticket remains tenant scoped")
    public void verifyFaultTicketReservationAndTenantBoundary() throws Exception {
        assertEquals(422, primary.getResponse().getStatus());
        assertTrue(json(primary).path("fieldErrors").path("reason").asString()
                .contains("open maintenance ticket"));
        assertEquals(404, secondary.getResponse().getStatus());
        assertEquals("CLOSED", jdbc.queryForObject(
                "select status from maintenance_ticket where id = ?", String.class, ticketId));
        assertTrue(availableAfterTicketClose, "closing the ticket restores availability before reservation");
        assertEquals("RESERVED", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, municipality.vehicleId()));
        assertEquals(201, resultAfterClosure.getResponse().getStatus());
        assertEquals("CONFIRMED", json(resultAfterClosure).path("status").asString());
    }

    @Given("a municipal administrator configures a restricted type and battery floor")
    public void prepareMunicipalBookingRules() throws Exception {
        resetState();
        municipality = fixture();
        long unrestrictedType = insertVehicleType(municipality, "standard-" + UUID.randomUUID());
        extraVehicleSerial = "MT-CUCUMBER-RULE-" + UUID.randomUUID();
        secondExtraVehicleSerial = "MT-CUCUMBER-RULE-" + UUID.randomUUID();
        extraVehicleId = insertVehicle(municipality, unrestrictedType, extraVehicleSerial);
        secondExtraVehicleId = insertVehicle(municipality, unrestrictedType, secondExtraVehicleSerial);
        String restriction = """
                [{"teamId":%d,"vehicleTypeIds":[%d]}]
                """.formatted(municipality.teamId(), municipality.vehicleTypeId());
        updateRules(municipality, 120, 40, 0, 10, "0.00", restriction);
        batteryStore.update(municipality.municipalityName(), municipality.vehicleSerial(), 80.0, Instant.now());
        batteryStore.update(municipality.municipalityName(), extraVehicleSerial, 80.0, Instant.now());
        batteryStore.update(municipality.municipalityName(), secondExtraVehicleSerial, 20.0, Instant.now());
    }

    @When("workers browse and reserve vehicles under those municipal rules")
    public void browseAndAttemptRestrictedAndLowBatteryReservations() throws Exception {
        primary = mockMvc.perform(get("/hubs/{hubId}/vehicles", municipality.originHubId())
                        .session(municipality.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
        secondary = mockMvc.perform(post("/reservations/immediate")
                        .session(municipality.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + municipality.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
        lowBatteryReservation = mockMvc.perform(post("/reservations/immediate")
                        .session(municipality.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + secondExtraVehicleId + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
    }

    @Then("the restricted type is absent from browse and each rejected booking identifies its rule")
    public void verifyMunicipalBookingRules() throws Exception {
        JsonNode browse = json(primary);
        assertEquals(2, browse.size());
        assertFalse(browse.toString().contains(municipality.vehicleSerial()),
                "the team-restricted vehicle type must not be offered");
        assertTrue(browse.toString().contains(extraVehicleSerial));
        assertTrue(browse.toString().contains(secondExtraVehicleSerial));
        assertTrue(json(secondary).path("fieldErrors").path("reason").asString()
                .contains("Team vehicle type rule violated"));
        assertTrue(json(lowBatteryReservation).path("fieldErrors").path("reason").asString()
                .contains("Minimum battery rule violated"));
        assertEquals(40, jdbc.queryForObject(
                "select min_reservation_battery_percent from municipality where id = ?",
                Integer.class, municipality.municipalityId()));
    }

    @Given("a municipality has a crowded hub and vehicles ready for paid reservations")
    public void prepareHubPaymentSnapshotFixture() throws Exception {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        extraVehicleSerial = "MT-CUCUMBER-PAY-" + UUID.randomUUID();
        secondExtraVehicleSerial = "MT-CUCUMBER-PAY-" + UUID.randomUUID();
        String thirdSerial = "MT-CUCUMBER-PAY-" + UUID.randomUUID();
        long typeId = municipality.vehicleTypeId();
        extraVehicleId = insertVehicle(municipality, typeId, extraVehicleSerial);
        secondExtraVehicleId = insertVehicle(municipality, typeId, secondExtraVehicleSerial);
        insertVehicle(municipality, typeId, thirdSerial);
        batteryStore.update(municipality.municipalityName(), municipality.vehicleSerial(), 80.0, Instant.now());
        batteryStore.update(municipality.municipalityName(), extraVehicleSerial, 80.0, Instant.now());
        batteryStore.update(municipality.municipalityName(), secondExtraVehicleSerial, 80.0, Instant.now());
        batteryStore.update(municipality.municipalityName(), thirdSerial, 80.0, Instant.now());
    }

    @When("its administrator changes rules and attempts to write another municipality's rules")
    public void updateHubPaymentRulesAndAttemptCrossTenantWrite() throws Exception {
        updateRules(municipality, 120, 25, 0, 3, "10.00", "[]");
        firstReservationId = createImmediateReservation(municipality, municipality.vehicleId());
        updateRules(municipality, 120, 25, 0, 3, "15.00", "[]");
        secondReservationId = createImmediateReservation(municipality, extraVehicleId);
        deniedConfiguration = mockMvc.perform(put("/municipalities/{id}/rules", otherMunicipality.municipalityId())
                        .session(municipality.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rulesRequest(180, 25, 0, 8, "99.00", "[]")))
                .andReturn();
    }

    @Then("hub alerts and new deposits use local rules while old snapshots and other tenants remain unchanged")
    public void verifyHubPaymentSnapshotsAndTenantDenial() {
        assertTrue(jdbc.queryForObject("""
                select count(*) from occupancy_alert
                where hub_id = ? and limit_type = 'MAXIMUM' and cleared_at is null
                """, Integer.class, municipality.originHubId()) > 0);
        assertEquals(0, jdbc.queryForObject(
                "select min_occupancy from hub where id = ?", Integer.class, municipality.originHubId()));
        assertEquals(3, jdbc.queryForObject(
                "select max_occupancy from hub where id = ?", Integer.class, municipality.originHubId()));
        assertEquals(new BigDecimal("10.00"), jdbc.queryForObject("""
                select amount from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_HOLD'
                """, BigDecimal.class, firstReservationId));
        assertEquals(new BigDecimal("15.00"), jdbc.queryForObject("""
                select amount from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_HOLD'
                """, BigDecimal.class, secondReservationId));
        assertEquals(new BigDecimal("10.00"), jdbc.queryForObject(
                "select deposit_charge from reservation where id = ?", BigDecimal.class, firstReservationId));
        assertEquals(new BigDecimal("15.00"), jdbc.queryForObject(
                "select deposit_charge from reservation where id = ?", BigDecimal.class, secondReservationId));
        assertEquals(2, jdbc.queryForObject("""
                select count(distinct rule_version_id) from reservation where id in (?, ?)
                """, Integer.class, firstReservationId, secondReservationId));
        assertEquals(404, deniedConfiguration.getResponse().getStatus());
        assertEquals(new BigDecimal("0.00"), jdbc.queryForObject(
                "select deposit_amount from municipality where id = ?", BigDecimal.class,
                otherMunicipality.municipalityId()));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from municipal_rule_version where municipality_id = ?
                """, Integer.class, otherMunicipality.municipalityId()));
    }

    @Given("municipal trip and readiness history spans multiple hubs and periods")
    public void prepareMunicipalDashboardData() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        var localDashboard = dashboardMunicipality(municipality);
        var otherDashboard = dashboardMunicipality(otherMunicipality);
        long selectedHub = municipality.originHubId();
        long secondHub = DashboardTestFixtures.hub(jdbc, localDashboard, "second-hub");
        long foreignHub = otherMunicipality.originHubId();
        var selectedVehicle = dashboardVehicle(municipality, selectedHub);
        var secondHubVehicle = DashboardTestFixtures.vehicle(jdbc, localDashboard, secondHub, "second-hub-vehicle");
        var foreignVehicle = dashboardVehicle(otherMunicipality, foreignHub);

        DashboardTestFixtures.vehicleStatus(jdbc, municipality.vehicleId(), null, "AVAILABLE", REPORT_FROM);
        DashboardTestFixtures.availability(
                jdbc, municipality.vehicleId(), "AVAILABLE", "UNAVAILABLE", REPORT_FROM.plusSeconds(1));
        DashboardTestFixtures.vehicleStatus(
                jdbc, secondHubVehicle.id(), null, "AVAILABLE", REPORT_FROM);
        DashboardTestFixtures.vehicleStatus(
                jdbc, foreignVehicle.id(), null, "AVAILABLE", REPORT_FROM);

        DashboardTestFixtures.trip(jdbc, localDashboard, selectedVehicle, selectedHub,
                REPORT_FROM.plusSeconds(60), REPORT_FROM.plusSeconds(1800));
        DashboardTestFixtures.trip(jdbc, localDashboard, selectedVehicle, selectedHub,
                REPORT_FROM.minus(Duration.ofDays(1)), REPORT_FROM.minus(Duration.ofDays(1)).plusSeconds(900));
        DashboardTestFixtures.trip(jdbc, localDashboard, secondHubVehicle, secondHub,
                REPORT_FROM.plusSeconds(60), REPORT_FROM.plusSeconds(3600));
        DashboardTestFixtures.trip(jdbc, otherDashboard, foreignVehicle, foreignHub,
                REPORT_FROM.plusSeconds(60), REPORT_FROM.plusSeconds(5400));

        DashboardTestFixtures.ticket(jdbc, localDashboard, selectedVehicle,
                REPORT_FROM.plusSeconds(3600), REPORT_FROM.plusSeconds(3 * 3600));
        DashboardTestFixtures.ticket(jdbc, localDashboard, secondHubVehicle,
                REPORT_FROM.plusSeconds(3600), REPORT_FROM.plusSeconds(9 * 3600));
        DashboardTestFixtures.ticket(jdbc, otherDashboard, foreignVehicle,
                REPORT_FROM.plusSeconds(3600), REPORT_FROM.plusSeconds(13 * 3600));
        selectedDashboardHubId = selectedHub;
        secondDashboardHubId = secondHub;
    }

    @When("the administrator filters indicators to one hub and one reporting period")
    public void readFilteredMunicipalDashboard() throws Exception {
        primary = mockMvc.perform(get("/dashboard/kpis")
                        .session(municipality.administratorSession())
                        .param("from", REPORT_FROM.toString())
                        .param("to", REPORT_TO.toString())
                        .param("hubId", Long.toString(selectedDashboardHubId)))
                .andExpect(status().isOk())
                .andReturn();
        secondary = mockMvc.perform(get("/dashboard/repair-time")
                        .session(municipality.administratorSession())
                        .param("from", REPORT_FROM.toString())
                        .param("to", REPORT_TO.toString())
                        .param("hubId", Long.toString(selectedDashboardHubId)))
                .andExpect(status().isOk())
                .andReturn();
        distributionResult = mockMvc.perform(get("/dashboard/hub-distribution")
                        .session(municipality.administratorSession())
                        .param("hubId", Long.toString(secondDashboardHubId)))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("only matching municipal data is counted and the availability target is marked missed")
    public void verifyFilteredDashboardAndTenantIsolation() throws Exception {
        JsonNode kpis = json(primary);
        JsonNode repairs = json(secondary);
        JsonNode distribution = json(distributionResult);
        assertEquals(1, kpis.path("tripsPerDay").size());
        assertEquals(1, kpis.path("tripsPerDay").get(0).path("tripCount").asInt());
        assertTrue(kpis.path("availabilityPercent").asDouble() < 90.0);
        assertEquals(90, kpis.path("availabilityTargetPercent").asInt());
        assertFalse(kpis.path("availabilityTargetMet").asBoolean());
        assertEquals(1, repairs.path("closedTicketCount").asInt());
        assertEquals(2.0, repairs.path("averageRepairTimeHours").asDouble(), 0.001);
        assertEquals(1, distribution.size());
        assertEquals(secondDashboardHubId, distribution.get(0).path("hubId").asLong());
        MvcResult unfiltered = mockMvc.perform(get("/dashboard/hub-distribution")
                        .session(municipality.administratorSession()))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(3, json(unfiltered).size());
    }

    @Given("one municipality has slow telemetry and an API error while another has separate metrics")
    public void prepareMunicipalServiceDegradation() {
        resetState();
        municipality = fixture();
        otherMunicipality = fixture();
        Instant now = Instant.now();
        technicalDataRepository.recordApiRequest(
                municipality.municipalityId(), now.minusSeconds(5), "POST", "/acceptance/local-error", 500, 35);
        technicalDataRepository.recordApiRequest(
                otherMunicipality.municipalityId(), now.minusSeconds(4), "GET", "/acceptance/foreign-error", 500, 999);
        assertTrue(telemetryProcessor.accept(new TelemetryEvent(
                municipality.municipalityName(),
                municipality.vehicleSerial(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", 70.0),
                now.minusSeconds(120),
                now)));
    }

    @When("the health monitor evaluates both municipalities and the administrator opens the alert")
    public void evaluateHealthAndOpenLocalAlert() throws Exception {
        healthMonitor.checkMunicipalities();
        primary = mockMvc.perform(get("/dashboard/technical").session(municipality.administratorSession()))
                .andExpect(status().isOk())
                .andReturn();
        long alertId = jdbc.queryForObject("""
                select id from municipal_service_alert
                where municipality_id = ? and component = 'API' and recovered_at is null
                order by id desc limit 1
                """, Long.class, municipality.municipalityId());
        secondary = mockMvc.perform(get("/dashboard/alerts/{id}", alertId)
                        .session(municipality.administratorSession()))
                .andExpect(status().isOk())
                .andReturn();
        foreignAlertAttempt = mockMvc.perform(get("/dashboard/alerts/{id}", alertId)
                        .session(otherMunicipality.administratorSession()))
                .andExpect(status().isNotFound())
                .andReturn();
        localAlertId = alertId;
    }

    @Then("local degradation and notification details are visible without exposing the other tenant")
    public void verifyLocalHealthSignalsAndScopedAlertDetails() throws Exception {
        JsonNode metrics = json(primary);
        JsonNode alert = json(secondary);
        assertTrue(metrics.path("degraded").asBoolean());
        assertEquals(1, metrics.path("requestCount").asInt());
        assertEquals(35, metrics.path("averageLatencyMs").asInt());
        assertEquals(100, metrics.path("errorRatePercent").asInt());
        assertTrue(metrics.path("averageTelemetryDelaySeconds").asDouble() >= 120.0);
        assertTrue(metrics.path("activeAlerts").size() >= 2);
        assertFalse(metrics.has("global"));
        assertTrue(hasAlertComponent(metrics.path("activeAlerts"), "API"));
        assertTrue(hasAlertComponent(metrics.path("activeAlerts"), "TELEMETRY"));
        assertTrue(jdbc.queryForObject("""
                select count(*) from notification
                where recipient_id = ? and notification_type = 'SERVICE_HEALTH_ALERT'
                """, Integer.class, municipality.administratorId()) >= 2);
        assertEquals("API", alert.path("component").asString());
        assertEquals("DEGRADED", alert.path("status").asString());
        assertTrue(alert.path("recentErrors").size() >= 1);
        assertEquals("/acceptance/local-error", alert.path("recentErrors").get(0).path("requestPath").asString());
        assertEquals(404, foreignAlertAttempt.getResponse().getStatus());
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from municipal_api_request_metric
                where municipality_id = ? and request_path = '/acceptance/foreign-error'
                """, Integer.class, municipality.municipalityId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from municipal_api_request_metric
                where municipality_id = ? and request_path = '/acceptance/foreign-error'
                """, Integer.class, otherMunicipality.municipalityId()));
        assertEquals(municipality.municipalityId(), jdbc.queryForObject("""
                select municipality_id from municipal_service_alert where id = ?
                """, Long.class, localAlertId));
    }

    private boolean processBattery(AcceptanceFixture fixture, double level, Instant eventTime) {
        return telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(),
                fixture.vehicleSerial(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", level),
                eventTime,
                eventTime.plusMillis(100)));
    }

    private boolean processFault(AcceptanceFixture fixture, String type, String severity, Instant eventTime) {
        return telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(),
                fixture.vehicleSerial(),
                TelemetryEventType.FAULT,
                Map.of("fault_type", type, "severity", severity),
                eventTime,
                eventTime.plusMillis(100)));
    }

    private int telemetryCount(long vehicleId) {
        return jdbc.queryForObject(
                "select count(*) from telemetry_event where vehicle_id = ?", Integer.class, vehicleId);
    }

    private boolean pendingMaintenance(long vehicleId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select pending_maintenance from vehicle where id = ?", Boolean.class, vehicleId));
    }

    private int availabilityCount(long vehicleId, String toStatus) {
        return jdbc.queryForObject("""
                select count(*) from availability_event where vehicle_id = ? and to_status = ?
                """, Integer.class, vehicleId, toStatus);
    }

    private long findTicket(long vehicleId, String type) {
        return jdbc.queryForObject("""
                select id from maintenance_ticket
                where vehicle_id = ? and type = ? and status <> 'CLOSED'
                order by id desc limit 1
                """, Long.class, vehicleId, type);
    }

    private void assertTicketStatus(long id, String nextStatus, MockHttpSession session) throws Exception {
        mockMvc.perform(patch("/tickets/{id}/status", id)
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"" + nextStatus + "\"}"))
                .andExpect(status().isOk());
    }

    private long insertTicket(
            AcceptanceFixture fixture, String type, String severity, Instant deadline, Long assigneeId) {
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, assignee_id, status, source
                ) values (?, ?, ?, ?, ?, ?, 'OPEN', 'MANUAL') returning id
                """, Long.class, fixture.municipalityId(), fixture.vehicleId(), type, severity,
                Timestamp.from(deadline), assigneeId);
    }

    private long insertUser(AcceptanceFixture fixture, String username, String role) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', ?, 'ACTIVE') returning id
                """, Long.class, fixture.municipalityId(), fixture.teamId(), username, username, role);
    }

    private long insertVehicleType(AcceptanceFixture fixture, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 60, 48, ?) returning id
                """, Long.class, name, fixture.municipalityId());
    }

    private long insertVehicle(AcceptanceFixture fixture, long typeId, String serial) {
        return jdbc.queryForObject("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    battery_percent, pending_maintenance, municipality_id
                ) values (?, ?, ?, 'AVAILABLE', true, false, 80, false, ?) returning id
                """, Long.class, serial, typeId, fixture.originHubId(), fixture.municipalityId());
    }

    private void updateRules(
            AcceptanceFixture fixture,
            int maxDuration,
            int minimumBattery,
            int hubMinimum,
            int hubMaximum,
            String deposit,
            String restrictions) throws Exception {
        mockMvc.perform(put("/municipalities/me/rules")
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(rulesRequest(
                                maxDuration, minimumBattery, hubMinimum, hubMaximum, deposit, restrictions)))
                .andExpect(status().isOk());
    }

    private String rulesRequest(
            int maxDuration,
            int minimumBattery,
            int hubMinimum,
            int hubMaximum,
            String deposit,
            String restrictions) {
        return """
                {
                  "maxTripDurationMinutes": %d,
                  "minimumBatteryPercent": %d,
                  "pickupWindowMinutes": 15,
                  "hubMinimumOccupancy": %d,
                  "hubMaximumOccupancy": %d,
                  "depositAmount": %s,
                  "overtimeRatePerMinute": 0.50,
                  "availabilityTargetPercent": 90,
                  "restrictedVehicleTypes": %s
                }
                """.formatted(maxDuration, minimumBattery, hubMinimum, hubMaximum, deposit, restrictions);
    }

    private long createImmediateReservation(AcceptanceFixture fixture, long vehicleId) throws Exception {
        MvcResult response = mockMvc.perform(post("/reservations/immediate")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + vehicleId + ",\"durationMinutes\":30}"))
                .andExpect(status().isCreated())
                .andReturn();
        return json(response).path("id").asLong();
    }

    private DashboardTestFixtures.MunicipalityFixture dashboardMunicipality(AcceptanceFixture fixture) {
        return new DashboardTestFixtures.MunicipalityFixture(
                fixture.municipalityId(), fixture.teamId(), fixture.administratorId(), fixture.municipalityName());
    }

    private DashboardTestFixtures.VehicleFixture dashboardVehicle(AcceptanceFixture fixture, long hubId) {
        return new DashboardTestFixtures.VehicleFixture(fixture.vehicleId(), fixture.vehicleSerial(), hubId);
    }

    private MockHttpSession session(AcceptanceFixture fixture, long userId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, fixture.teamId());
        return session;
    }

    private boolean containsNotification(JsonNode notifications, long id, String type) {
        for (JsonNode notification : notifications) {
            if (notification.path("ticketId").asLong() == id
                    && notification.path("type").asString().equals(type)) {
                return true;
            }
        }
        return false;
    }

    private JsonNode json(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private AcceptanceFixture fixture() {
        return AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    private void resetState() {
        municipality = null;
        otherMunicipality = null;
        primary = null;
        secondary = null;
        ticketId = 0;
        secondaryTicketId = 0;
        extraVehicleId = 0;
        secondExtraVehicleId = 0;
        extraVehicleSerial = null;
        secondExtraVehicleSerial = null;
        extraTechnicianId = 0;
        firstReservationId = 0;
        secondReservationId = 0;
        deniedConfiguration = null;
        distributionResult = null;
        lowBatteryReservation = null;
        resultAfterClosure = null;
        foreignAlertAttempt = null;
        localAlertId = 0;
        selectedDashboardHubId = 0;
        secondDashboardHubId = 0;
        telemetryAccepted = false;
        blockedAfterBatteryRecovery = false;
        availableAfterTicketClose = false;
        reservationWhileRestricted = null;
    }

    private boolean hasAlertComponent(JsonNode alerts, String component) {
        for (JsonNode alert : alerts) {
            if (alert.path("component").asString().equals(component)) {
                return true;
            }
        }
        return false;
    }
}
