package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.services.HubOccupancyMonitor;
import pt.ua.MovingTree.services.telemetry.TelemetryEventProcessor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Runs one real application workflow for each story tag in the feature file.
 * The scenarios share fixture mechanics, but each story branch calls its own
 * controller/service boundary and verifies persisted or returned behavior.
 */
public class UserStorySteps {
    private static final String SIMULATOR_KEY = "test-simulator-api-key";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private BatteryTelemetryStore batteryStore;
    @Autowired private TelemetryEventProcessor telemetryProcessor;
    @Autowired private HubRepository hubRepository;
    @Autowired private HubOccupancyMonitor occupancyMonitor;
    @Autowired private MunicipalTechnicalDataRepository technicalDataRepository;
    @Autowired private ObjectMapper objectMapper;

    private AcceptanceFixture fixture;
    private String storyId;
    private MvcResult result;
    private long resultId;
    private long secondaryId;
    private long createdUserId;
    private MockHttpSession authenticatedSession;

    @Given("the acceptance fixture for {string} is prepared")
    public void prepareFixture(String id) {
        storyId = id;
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
        result = null;
        resultId = 0;
        secondaryId = 0;
        createdUserId = 0;
        authenticatedSession = null;
    }

    @Then("the resulting state is visible and consistent")
    public void verifyOutcome() throws Exception {
        assertNotNull(result, "the story workflow must produce an observable response");
        int responseStatus = result.getResponse().getStatus();
        if (storyId.equals("US-22")) {
            assertEquals(422, responseStatus, "the configured maximum duration must be enforced");
            assertTrue(result.getResponse().getContentAsString().contains("Maximum duration"));
            assertTrue(result.getResponse().getContentAsString().contains("120 minutes"));
        } else {
            assertTrue(responseStatus >= 200 && responseStatus < 300,
                    "unexpected response: " + result.getResponse().getContentAsString());
        }
        switch (storyId) {
            case "US-01" -> {
                assertEquals("ACTIVE", jdbc.queryForObject(
                        "select status from app_user where id = ?", String.class, createdUserId));
                assertEquals(fixture.teamId(), jdbc.queryForObject(
                        "select team_id from app_user where id = ?", Long.class, createdUserId));
            }
            case "US-03" -> assertEquals(1, jdbc.queryForObject("""
                    select count(*) from vehicle v join vehicle_type t on t.id = v.vehicle_type_id
                    where v.id = ? and t.name = 'Cucumber Cargo'
                    """, Integer.class, resultId));
            case "US-04" -> assertTrue(vehicleActive());
            case "US-05" -> assertEquals(secondaryId, jdbc.queryForObject(
                    "select hub_id from vehicle where id = ?", Long.class, fixture.vehicleId()));
            case "US-06" -> assertEquals(0, jdbc.queryForObject("""
                    select count(*) from occupancy_alert where hub_id = ?
                      and limit_type = 'MINIMUM' and cleared_at is null
                    """, Integer.class, fixture.originHubId()));
            case "US-07", "US-08", "US-12", "US-15" ->
                assertTrue(result.getResponse().getContentAsString().contains(fixture.vehicleSerial()),
                        "expected vehicle serial in response: " + result.getResponse().getContentAsString());
            case "US-14" -> {
                assertTrue(result.getResponse().getContentAsString().contains(fixture.vehicleSerial()));
                assertTrue(result.getResponse().getContentAsString().contains("DEPOSIT_HOLD"));
                assertTrue(result.getResponse().getContentAsString().contains("testTransaction"));
            }
            case "US-20" -> assertEquals(1, jdbc.queryForObject("""
                    select count(*) from maintenance_ticket_intervention
                    where ticket_id = ? and intervention_type = 'REPAIR'
                    """, Integer.class, resultId));
            case "US-09" -> assertEquals("RESERVED", jdbc.queryForObject(
                    "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
            case "US-10" -> assertEquals("CANCELLED", jdbc.queryForObject(
                    "select status from reservation where id = ?", String.class, resultId));
            case "US-11" -> {
                assertEquals("AVAILABLE", jdbc.queryForObject(
                        "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
                assertEquals(fixture.destinationHubId(), jdbc.queryForObject(
                        "select hub_id from vehicle where id = ?", Long.class, fixture.vehicleId()));
            }
            case "US-13" -> assertEquals(1, jdbc.queryForObject("""
                    select count(*) from ledger_entry where reservation_id = ?
                      and entry_type = 'DEPOSIT_HOLD' and test_transaction = true
                    """, Integer.class, resultId));
            case "US-16" -> {
                assertEquals(42.0, jdbc.queryForObject(
                        "select battery_percent from vehicle where id = ?", Double.class, fixture.vehicleId()));
                assertEquals(1, jdbc.queryForObject("""
                        select count(*) from telemetry_event where vehicle_id = ? and event_type = 'BATTERY'
                        """, Integer.class, fixture.vehicleId()));
            }
            case "US-17" -> {
                assertEquals(60.0, jdbc.queryForObject(
                        "select battery_percent from vehicle where id = ?", Double.class, fixture.vehicleId()));
                assertEquals(2, jdbc.queryForObject("""
                        select count(*) from availability_event where vehicle_id = ?
                          and to_status in ('UNAVAILABLE', 'AVAILABLE')
                        """, Integer.class, fixture.vehicleId()));
            }
            case "US-18" -> assertEquals(1, jdbc.queryForObject("""
                    select count(*) from maintenance_ticket where id = ? and status = 'OPEN'
                      and assignee_id = ?
                    """, Integer.class, resultId, fixture.technicianId()));
            case "US-19" -> assertEquals(1, jdbc.queryForObject("""
                    select count(*) from maintenance_ticket where id = ? and source = 'FIELD_REPORT'
                    """, Integer.class, resultId));
            case "US-21" -> assertEquals(1, jdbc.queryForObject("""
                    select count(*) from maintenance_ticket where vehicle_id = ?
                      and type = 'motor_overheat' and source = 'TELEMETRY' and status <> 'CLOSED'
                    """, Integer.class, fixture.vehicleId()));
            case "US-22" -> assertEquals(25, jdbc.queryForObject(
                    "select min_reservation_battery_percent from municipality where id = ?",
                    Integer.class, fixture.municipalityId()));
            case "US-23" -> {
                JsonNode kpis = json(result);
                assertTrue(kpis.has("utilizationPercent"));
                assertTrue(kpis.has("availabilityPercent"));
                assertTrue(kpis.has("tripsPerDay"));
            }
            case "SC-24" -> {
                JsonNode technical = json(result);
                assertEquals(1, technical.path("requestCount").asInt());
                assertEquals(20, technical.path("averageLatencyMs").asInt());
                assertFalse(technical.has("global"));
            }
            default -> { }
        }
    }

    @When("Francisca registers and activates a user in her municipality")
    public void registerAndActivateUser() throws Exception {
        String username = fixture.municipalityName() + "-new";
        result = mockMvc.perform(post("/users")
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Worker","username":"%s","password":"%s",
                                 "role":"FIELD_WORKER","teamId":%d,"municipalityId":999999}
                                """.formatted(username, fixture.password(), fixture.teamId())))
                .andExpect(status().isCreated())
                .andReturn();
        createdUserId = json(result).path("id").asLong();
        assertEquals("INACTIVE", json(result).path("status").asString());
        assertEquals(fixture.municipalityId(), json(result).path("municipalityId").asLong());
        result = mockMvc.perform(patch("/users/{id}/status", createdUserId)
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo signs in and attempts a fleet-operator-only action")
    public void signInWithRoleRestrictions() throws Exception {
        result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(fixture.username(), fixture.password())))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("FIELD_WORKER", json(result).path("role").asString());
        authenticatedSession = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(authenticatedSession);
        mockMvc.perform(get("/users").session(fixture.workerSession()))
                .andExpect(status().isForbidden());
    }

    @When("André creates a cargo-bike type and registers a vehicle")
    public void registerVehicleTypeAndVehicle() throws Exception {
        result = mockMvc.perform(post("/vehicle-types")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Cucumber Cargo","batteryCapacity":500,
                                 "maxLoad":60,"autonomy":48}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long typeId = json(result).path("id").asLong();
        String serial = "MT-CUCUMBER-CREATED-" + UUID.randomUUID();
        result = mockMvc.perform(post("/vehicles")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"%s","vehicleTypeId":%d,"hubId":%d}
                                """.formatted(serial, typeId, fixture.originHubId())))
                .andExpect(status().isCreated())
                .andReturn();
        resultId = json(result).path("id").asLong();
    }

    @When("André deactivates and reactivates an available vehicle")
    public void deactivateAndReactivateVehicle() throws Exception {
        mockMvc.perform(patch("/vehicles/{id}/activation", fixture.vehicleId())
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk());
        assertFalse(vehicleActive());
        result = mockMvc.perform(patch("/vehicles/{id}/activation", fixture.vehicleId())
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("André registers a hub and transfers a vehicle there")
    public void registerHubAndTransferVehicle() throws Exception {
        result = mockMvc.perform(post("/hubs")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Cucumber Green Hub","latitude":38.72,
                                 "longitude":-9.14,"greenSpace":true}
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        long destinationHubId = json(result).path("id").asLong();
        result = mockMvc.perform(post("/vehicles/{id}/transfer", fixture.vehicleId())
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetHubId\":" + destinationHubId + "}"))
                .andExpect(status().isOk())
                .andReturn();
        secondaryId = destinationHubId;
    }

    @When("André resolves a hub occupancy breach by transferring a vehicle")
    public void raiseAndResolveOccupancyAlert() throws Exception {
        jdbc.update("update hub set min_occupancy = 2, max_occupancy = 5 where id = ?",
                fixture.originHubId());
        occupancyMonitor.recalculate(hubRepository.findById(fixture.originHubId()).orElseThrow());
        assertTrue(jdbc.queryForObject("""
                select count(*) from occupancy_alert
                where hub_id = ? and limit_type = 'MINIMUM' and cleared_at is null
                """, Integer.class, fixture.originHubId()) > 0);
        long extraVehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 60, 48, ?) returning id
                """, Long.class, fixture.municipalityName() + "-extra-type", fixture.municipalityId());
        long extraVehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    battery_percent, pending_maintenance, municipality_id)
                values (?, ?, ?, 'AVAILABLE', true, false, 80, false, ?) returning id
                """, Long.class, "MT-CUCUMBER-EXTRA-" + UUID.randomUUID(), extraVehicleTypeId,
                fixture.destinationHubId(), fixture.municipalityId());
        mockMvc.perform(post("/vehicles/{id}/transfer", extraVehicleId)
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetHubId\":" + fixture.originHubId() + "}"))
                .andExpect(status().isOk());
        result = mockMvc.perform(get("/hubs/overview").session(fixture.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
        secondaryId = extraVehicleId;
    }

    @When("Paulo filters bookable vehicles by type, load and autonomy")
    public void browseBookableVehicles() throws Exception {
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 80.0, Instant.now());
        result = mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.originHubId())
                        .session(fixture.workerSession())
                        .param("typeId", Long.toString(fixture.vehicleTypeId()))
                        .param("minLoad", "50")
                        .param("minAutonomy", "30"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo requests a recommendation for his task load and distance")
    public void recommendSuitableVehicle() throws Exception {
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 80.0, Instant.now());
        result = mockMvc.perform(post("/recommendations")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":%d,"loadKg":50,"distanceKm":12}
                                """.formatted(fixture.originHubId())))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo immediately reserves an available vehicle")
    public void reserveVehicle() throws Exception {
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 80.0, Instant.now());
        result = mockMvc.perform(post("/reservations/immediate")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isCreated())
                .andReturn();
        resultId = json(result).path("id").asLong();
    }

    @When("Paulo cancels an unstarted reservation")
    public void cancelReservation() throws Exception {
        reserveVehicle();
        result = mockMvc.perform(post("/reservations/{id}/cancel", resultId)
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo ends a trip at an authorized destination hub")
    public void completeTripAtAnotherHub() throws Exception {
        reserveVehicle();
        long reservationId = resultId;
        result = mockMvc.perform(post("/trips")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        long tripId = json(result).path("id").asLong();
        result = mockMvc.perform(post("/trips/{id}/end", tripId)
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.destinationHubId() + "}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo opens his trip history")
    public void listOwnTripHistory() throws Exception {
        completeTripAtAnotherHub();
        result = mockMvc.perform(get("/trips").session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Francisca configures charges and Paulo starts a vehicle use")
    public void configureAndHoldDeposit() throws Exception {
        result = mockMvc.perform(put("/municipalities/me/payment-config")
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"depositAmount\":10.00,\"overtimeRatePerMinute\":0.50}"))
                .andExpect(status().isOk())
                .andReturn();
        reserveVehicle();
    }

    @When("Francisca consults payment history for her team")
    public void consultTeamPayments() throws Exception {
        configureAndHoldDeposit();
        result = mockMvc.perform(get("/payments")
                        .session(fixture.administratorSession())
                        .param("teamId", Long.toString(fixture.teamId())))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("the simulator requests the authenticated fleet registry")
    public void exposeSimulatorFleet() throws Exception {
        result = mockMvc.perform(get("/internal/simulator/fleet")
                        .header("X-Simulator-Api-Key", SIMULATOR_KEY))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("battery telemetry arrives for a registered vehicle")
    public void consumeBatteryTelemetry() {
        Instant eventTime = Instant.now().minusSeconds(1);
        boolean accepted = telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(), fixture.vehicleSerial(), TelemetryEventType.BATTERY,
                Map.of("battery_level", 42.0), eventTime, Instant.now()));
        assertTrue(accepted);
        try {
            result = mockMvc.perform(get("/fleet/live").session(fixture.operatorSession()))
                    .andExpect(status().isOk())
                    .andReturn();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @When("low battery blocks booking and a later charge restores availability")
    public void blockVehicleForLowBattery() throws Exception {
        Instant eventTime = Instant.now().minusSeconds(10);
        assertTrue(telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(), fixture.vehicleSerial(), TelemetryEventType.BATTERY,
                Map.of("battery_level", 18.0), eventTime, Instant.now())));
        assertTrue(Boolean.TRUE.equals(jdbc.queryForObject(
                "select pending_maintenance from vehicle where id = ?", Boolean.class, fixture.vehicleId())));
        mockMvc.perform(post("/reservations/immediate")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity());
        assertTrue(telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(), fixture.vehicleSerial(), TelemetryEventType.BATTERY,
                Map.of("battery_level", 60.0), eventTime.plusSeconds(5), Instant.now())));
        result = mockMvc.perform(get("/fleet/live").session(fixture.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("André creates a maintenance ticket and assigns a technician")
    public void createAndAssignTicket() throws Exception {
        result = mockMvc.perform(post("/tickets")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleId":%d,"type":"brake_failure","severity":"HIGH"}
                                """.formatted(fixture.vehicleId())))
                .andExpect(status().isCreated())
                .andReturn();
        resultId = json(result).path("id").asLong();
        result = mockMvc.perform(patch("/tickets/{id}/assign", resultId)
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technicianId\":" + fixture.technicianId() + "}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo reports a vehicle problem with a photo")
    public void reportVehicleProblem() throws Exception {
        MockMultipartFile photo = new MockMultipartFile("photo", "fault.png", "image/png", new byte[] {
                (byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 0x01, 0x02
        });
        result = mockMvc.perform(multipart("/tickets/reports")
                        .file(photo)
                        .session(fixture.workerSession())
                        .param("vehicleId", Long.toString(fixture.vehicleId()))
                        .param("description", "Front brake loses pressure"))
                .andExpect(status().isCreated())
                .andReturn();
        resultId = json(result).path("id").asLong();
    }

    @When("Pedro records a repair intervention on an assigned ticket")
    public void recordTechnicianIntervention() throws Exception {
        createAndAssignTicket();
        mockMvc.perform(post("/tickets/{id}/interventions", resultId)
                        .session(fixture.technicianSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"type":"REPAIR","notes":"Replaced the front brake pad"}
                                """))
                .andExpect(status().isCreated());
        result = mockMvc.perform(get("/technician/tickets").session(fixture.technicianSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("a critical telemetry fault arrives for a vehicle")
    public void createTicketFromTelemetryFault() {
        Instant eventTime = Instant.now().minusSeconds(3);
        boolean accepted = telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(), fixture.vehicleSerial(), TelemetryEventType.FAULT,
                Map.of("fault_type", "motor_overheat", "severity", "critical"), eventTime, Instant.now()));
        assertTrue(accepted);
        assertTrue(telemetryProcessor.accept(new TelemetryEvent(
                fixture.municipalityName(), fixture.vehicleSerial(), TelemetryEventType.FAULT,
                Map.of("fault_type", "motor_overheat", "severity", "critical"),
                eventTime.plusSeconds(1), Instant.now())));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from maintenance_ticket where vehicle_id = ?
                  and type = 'motor_overheat' and source = 'TELEMETRY'
                """, Integer.class, fixture.vehicleId()));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from maintenance_ticket_telemetry_event link
                join maintenance_ticket ticket on ticket.id = link.ticket_id
                where ticket.vehicle_id = ? and ticket.type = 'motor_overheat'
                """, Integer.class, fixture.vehicleId()));
        try {
            result = mockMvc.perform(get("/tickets").session(fixture.operatorSession()))
                    .andExpect(status().isOk())
                    .andReturn();
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }

    @When("Francisca configures the rules for her municipality")
    public void applyMunicipalRules() throws Exception {
        mockMvc.perform(put("/municipalities/me/rules")
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maxTripDurationMinutes":120,"minimumBatteryPercent":25,
                                 "pickupWindowMinutes":15,"hubMinimumOccupancy":1,
                                 "hubMaximumOccupancy":5,"depositAmount":10.00,
                                 "overtimeRatePerMinute":0.50,"availabilityTargetPercent":90,
                                 "restrictedVehicleTypes":[]}
                                """))
                .andExpect(status().isOk())
                .andReturn();
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 80.0, Instant.now());
        result = mockMvc.perform(post("/reservations/immediate")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":180}"))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
    }

    @When("Francisca reviews her municipal service indicators")
    public void readMunicipalIndicators() throws Exception {
        Instant now = Instant.now();
        Instant from = now.minusSeconds(7 * 24 * 60 * 60);
        Instant to = now.plusSeconds(60);
        pt.ua.MovingTree.support.DashboardTestFixtures.MunicipalityFixture dashboardFixture =
                new pt.ua.MovingTree.support.DashboardTestFixtures.MunicipalityFixture(
                        fixture.municipalityId(), fixture.teamId(), fixture.administratorId(),
                        fixture.municipalityName());
        pt.ua.MovingTree.support.DashboardTestFixtures.VehicleFixture dashboardVehicle =
                new pt.ua.MovingTree.support.DashboardTestFixtures.VehicleFixture(
                        fixture.vehicleId(), fixture.vehicleSerial(), fixture.originHubId());
        pt.ua.MovingTree.support.DashboardTestFixtures.vehicleStatus(
                jdbc, fixture.vehicleId(), null, "AVAILABLE", now.minusSeconds(3600));
        pt.ua.MovingTree.support.DashboardTestFixtures.trip(
                jdbc, dashboardFixture, dashboardVehicle, fixture.originHubId(),
                now.minusSeconds(3600), now.minusSeconds(1800));
        pt.ua.MovingTree.support.DashboardTestFixtures.ticket(
                jdbc, dashboardFixture, dashboardVehicle,
                now.minusSeconds(24 * 3600), now.minusSeconds(12 * 3600));
        result = mockMvc.perform(get("/dashboard/kpis")
                        .session(fixture.administratorSession())
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode kpis = json(result);
        assertEquals(1, kpis.path("tripsPerDay").get(0).path("tripCount").asInt());
        assertTrue(kpis.path("availabilityTargetMet").asBoolean());

        JsonNode repairs = json(mockMvc.perform(get("/dashboard/repair-time")
                        .session(fixture.administratorSession())
                        .param("from", from.toString())
                        .param("to", to.toString())
                        .param("hubId", Long.toString(fixture.originHubId())))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(1, repairs.path("closedTicketCount").asInt());
        assertEquals(12, repairs.path("averageRepairTimeHours").asInt());

        JsonNode distribution = json(mockMvc.perform(get("/dashboard/hub-distribution")
                        .session(fixture.administratorSession()))
                .andExpect(status().isOk())
                .andReturn());
        boolean originHubPresent = false;
        for (JsonNode hub : distribution) {
            if (hub.path("hubId").asLong() == fixture.originHubId()) {
                assertEquals(1, hub.path("vehicleCount").asInt());
                originHubPresent = true;
            }
        }
        assertTrue(originHubPresent);
    }

    @When("Francisca reviews local technical service performance")
    public void readMunicipalServiceHealth() throws Exception {
        technicalDataRepository.recordApiRequest(fixture.municipalityId(), Instant.now(),
                "GET", "/vehicles", 200, 20);
        long otherMunicipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id",
                Long.class, fixture.municipalityName() + "-other");
        technicalDataRepository.recordApiRequest(otherMunicipalityId, Instant.now(),
                "GET", "/vehicles", 500, 900);
        result = mockMvc.perform(get("/dashboard/technical").session(fixture.administratorSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @When("Paulo reserves, rides, and returns a vehicle across the platform")
    public void completeCrossWorkflow() throws Exception {
        jdbc.update("""
                update municipality set max_reservation_duration_minutes = 1,
                    deposit_amount = 10.00, overtime_rate_per_minute = 0.50
                where id = ?
                """, fixture.municipalityId());
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 80.0, Instant.now());
        result = mockMvc.perform(post("/reservations/immediate")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":1}"))
                .andExpect(status().isCreated())
                .andReturn();
        long reservationId = json(result).path("id").asLong();
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry where reservation_id = ?
                  and entry_type = 'DEPOSIT_HOLD' and amount = 10 and test_transaction = true
                """, Integer.class, reservationId));
        result = mockMvc.perform(post("/trips")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        long tripId = json(result).path("id").asLong();
        jdbc.update("update trip set started_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(120)), tripId);
        result = mockMvc.perform(post("/trips/{id}/end", tripId)
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.destinationHubId() + "}"))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertEquals(fixture.destinationHubId(), jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry where trip_id = ?
                  and entry_type = 'DEPOSIT_RELEASE' and test_transaction = true
                """, Integer.class, tripId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry where trip_id = ?
                  and entry_type = 'OVERTIME_CHARGE' and amount = 0.50 and test_transaction = true
                """, Integer.class, tripId));
        result = mockMvc.perform(get("/trips/{id}/charges", tripId).session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode charges = json(result);
        assertEquals(10.5, charges.path("total").asDouble(), 0.001);
    }

    @When("a signed-out user signs in again after a role change")
    public void invalidateSessionAndRefreshPermissions() throws Exception {
        MvcResult login = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(fixture.username(), fixture.password())))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession oldSession = (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(oldSession);
        mockMvc.perform(post("/auth/logout").session(oldSession)).andExpect(status().isNoContent());
        mockMvc.perform(get("/auth/me").session(oldSession)).andExpect(status().isUnauthorized());

        mockMvc.perform(put("/users/{id}", fixture.workerId())
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"FLEET_OPERATOR\"}"))
                .andExpect(status().isOk());
        MvcResult updatedLogin = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(fixture.username(), fixture.password())))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals("FLEET_OPERATOR", json(updatedLogin).path("role").asString());
        result = mockMvc.perform(get("/auth/me")
                        .session((MockHttpSession) updatedLogin.getRequest().getSession(false)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode permissions = json(result).path("permissions");
        assertTrue(permissions.toString().contains("FLEET_MANAGEMENT"));
        assertFalse(permissions.toString().contains("VEHICLE_RECOMMENDATIONS"));
    }

    private boolean vehicleActive() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select active from vehicle where id = ?", Boolean.class, fixture.vehicleId()));
    }

    private JsonNode json(MvcResult mvcResult) throws Exception {
        return objectMapper.readTree(mvcResult.getResponse().getContentAsString());
    }

}
