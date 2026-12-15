package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** HTTP-level alternative-flow acceptance coverage for US-01 through US-08. */
public class UserStory01To08AlternativeSteps {
    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private BatteryTelemetryStore batteryStore;
    @Autowired private ObjectMapper objectMapper;

    private AcceptanceFixture fixture;
    private MvcResult result;
    private MvcResult secondResult;
    private MvcResult thirdResult;
    private MvcResult fourthResult;
    private long historyTripId;
    private long historyTicketId;
    private long foreignUserId;
    private long foreignHubId;
    private long foreignVehicleId;
    private long maintenanceVehicleId;
    private String foreignUsername;
    private String foreignVehicleSerial;
    private String changedVehicleSerial;
    private String bestRecommendationSerial;
    private String restrictedTypeName;

    @Given("a fresh alternative-flow fixture for {string} is initialized")
    public void initializeAlternativeFlowFixture(String storyId) {
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
        result = null;
        secondResult = null;
        thirdResult = null;
        fourthResult = null;
        historyTripId = 0;
        historyTicketId = 0;
        foreignUserId = 0;
        foreignHubId = 0;
        foreignVehicleId = 0;
        maintenanceVehicleId = 0;
        foreignUsername = null;
        foreignVehicleSerial = null;
        changedVehicleSerial = null;
        bestRecommendationSerial = null;
        restrictedTypeName = null;
        assertTrue(storyId.matches("US-0[1-8]"));
    }

    @When("the municipal administrator changes the worker role after trip and report history exists")
    public void changeRoleWithExistingHistory() throws Exception {
        historyTripId = seedPastTrip(fixture.workerId(), fixture.vehicleId(), fixture.originHubId());
        historyTicketId = seedTicket(fixture.vehicleId(), fixture.workerId());
        result = mockMvc.perform(put("/users/{id}", fixture.workerId())
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"FIELD_TECHNICIAN\"}"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("the role change leaves both historical records available")
    public void verifyRoleChangeRetainsUserHistory() throws Exception {
        assertEquals("FIELD_TECHNICIAN", json(result).path("role").asString());
        assertEquals("FIELD_TECHNICIAN", jdbc.queryForObject(
                "select role from app_user where id = ?", String.class, fixture.workerId()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from trip where id = ? and user_id = ? and status = 'PAST'",
                Integer.class, historyTripId, fixture.workerId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ticket_event
                where ticket_id = ? and actor_id = ? and event_type = 'CREATED'
                """, Integer.class, historyTicketId, fixture.workerId()));
    }

    @When("the municipal administrator looks up and updates a foreign account")
    public void accessForeignMunicipalAccount() throws Exception {
        long municipalityId = createMunicipality(fixture.municipalityName() + "-other");
        long teamId = createTeam(municipalityId, "foreign-team");
        foreignUsername = fixture.municipalityName() + "-foreign-worker";
        foreignUserId = insertUser(municipalityId, teamId, foreignUsername, "FIELD_WORKER", "ACTIVE");
        result = mockMvc.perform(get("/users/{id}", foreignUserId)
                        .session(fixture.administratorSession()))
                .andExpect(status().isNotFound())
                .andReturn();
        secondResult = mockMvc.perform(put("/users/{id}", foreignUserId)
                        .session(fixture.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"role\":\"FLEET_OPERATOR\"}"))
                .andExpect(status().isNotFound())
                .andReturn();
    }

    @Then("both foreign-account requests conceal the account and leave it unchanged")
    public void verifyForeignAccountIsConcealed() throws Exception {
        assertEquals(result.getResponse().getContentAsString(), secondResult.getResponse().getContentAsString());
        assertFalse(result.getResponse().getContentAsString().contains(foreignUsername));
        assertEquals("FIELD_WORKER", jdbc.queryForObject(
                "select role from app_user where id = ?", String.class, foreignUserId));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from app_user
                where id = ? and municipality_id = ?
                """, Integer.class, foreignUserId, fixture.municipalityId()));
    }

    @When("a worker submits wrong credentials and an inactive account submits its password")
    public void attemptWrongAndInactiveSignIns() throws Exception {
        result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"definitely-wrong"}
                                """.formatted(fixture.username())))
                .andExpect(status().isUnauthorized())
                .andReturn();
        String inactiveUsername = fixture.municipalityName() + "-inactive-worker";
        insertUser(fixture.municipalityId(), fixture.teamId(), inactiveUsername, "FIELD_WORKER", "INACTIVE");
        jdbc.update("update app_user set password_hash = ? where username = ?",
                passwordEncoder.encode(fixture.password()), inactiveUsername);
        secondResult = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(inactiveUsername, fixture.password())))
                .andExpect(status().isUnauthorized())
                .andReturn();
    }

    @Then("both sign-in failures are indistinguishable generic denials")
    public void verifyGenericSignInDenials() throws Exception {
        assertEquals(json(result), json(secondResult));
        assertEquals("Invalid credentials", json(result).path("message").asString());
        assertFalse(result.getResponse().getContentAsString().contains("definitely-wrong"));
        assertFalse(result.getResponse().getContentAsString().contains("inactive-worker"));
    }

    @When("the worker browses local vehicles and requests a foreign hub")
    public void browseLocalAndForeignTenantData() throws Exception {
        long municipalityId = createMunicipality(fixture.municipalityName() + "-foreign");
        foreignHubId = createHub(municipalityId, "foreign-hub");
        long foreignTypeId = createVehicleType(municipalityId, "foreign-type", 500, 60, 48);
        foreignVehicleSerial = "MT-FOREIGN-" + UUID.randomUUID();
        foreignVehicleId = insertVehicle(foreignVehicleSerial, foreignTypeId, foreignHubId,
                municipalityId, "AVAILABLE", true, false, 85.0, false);
        result = mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.originHubId())
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
        secondResult = mockMvc.perform(get("/hubs/{hubId}/vehicles", foreignHubId)
                        .session(fixture.workerSession()))
                .andExpect(status().isNotFound())
                .andReturn();
        thirdResult = mockMvc.perform(get("/vehicle-types")
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("only local fleet data is returned and the foreign hub is hidden")
    public void verifyWorkerTenantBoundaries() throws Exception {
        JsonNode localVehicles = json(result);
        assertEquals(1, localVehicles.size());
        assertEquals(fixture.vehicleSerial(), localVehicles.get(0).path("uniqueSerial").asString());
        assertFalse(result.getResponse().getContentAsString().contains(foreignVehicleSerial));
        assertEquals(404, secondResult.getResponse().getStatus());
        for (JsonNode type : json(thirdResult)) {
            assertFalse(type.path("name").asString().contains("foreign-type"));
        }
    }

    @When("the operator edits and removes a vehicle with recorded history")
    public void editAndRemoveVehicleWithHistory() throws Exception {
        historyTripId = seedPastTrip(fixture.workerId(), fixture.vehicleId(), fixture.originHubId());
        historyTicketId = seedTicketWithIntervention(fixture.vehicleId());
        long updatedTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-updated-cargo", 700, 75, 55);
        changedVehicleSerial = "MT-EDITED-" + UUID.randomUUID();
        result = mockMvc.perform(put("/vehicles/{id}", fixture.vehicleId())
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"%s","vehicleTypeId":%d,"hubId":%d,"status":"AVAILABLE"}
                                """.formatted(changedVehicleSerial, updatedTypeId, fixture.originHubId())))
                .andExpect(status().isOk())
                .andReturn();
        assertEquals(changedVehicleSerial, json(result).path("uniqueSerial").asString());
        assertEquals(75, json(result).path("type").path("maxLoad").asInt());
        secondResult = mockMvc.perform(delete("/vehicles/{id}", fixture.vehicleId())
                        .session(fixture.operatorSession()))
                .andExpect(status().isNoContent())
                .andReturn();
        thirdResult = mockMvc.perform(get("/vehicles/{id}/status-history", fixture.vehicleId())
                        .session(fixture.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
        fourthResult = mockMvc.perform(get("/vehicles/{id}/maintenance-history", fixture.vehicleId())
                        .session(fixture.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("the vehicle is removed from inventory but its history remains accessible")
    public void verifyVehicleHistoryAfterRemoval() throws Exception {
        assertTrue(jdbc.queryForObject(
                "select deleted from vehicle where id = ?", Boolean.class, fixture.vehicleId()));
        assertEquals(changedVehicleSerial, jdbc.queryForObject(
                "select unique_serial from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from trip where id = ? and vehicle_id = ? and status = 'PAST'",
                Integer.class, historyTripId, fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from maintenance_ticket_intervention
                where ticket_id = ? and vehicle_id = ? and intervention_type = 'REPAIR'
                """, Integer.class, historyTicketId, fixture.vehicleId()));
        assertEquals(1, json(fourthResult).path("content").size());
        assertEquals("Recorded repair", json(fourthResult).path("content").get(0).path("notes").asString());
        assertTrue(json(thirdResult).has("content"));
    }

    @When("the operator submits a duplicate serial and a negative type capacity")
    public void submitInvalidFleetRecords() throws Exception {
        result = mockMvc.perform(post("/vehicles")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"%s","vehicleTypeId":%d,"hubId":%d}
                                """.formatted(fixture.vehicleSerial(), fixture.vehicleTypeId(),
                                fixture.originHubId())))
                .andExpect(status().isConflict())
                .andReturn();
        secondResult = postInvalidVehicleType("batteryCapacity", -1, 60, 48);
        thirdResult = postInvalidVehicleType("maxLoad", 500, -1, 48);
        fourthResult = postInvalidVehicleType("autonomy", 500, 60, -1);
    }

    @Then("each invalid field is identified and neither invalid record is stored")
    public void verifyInvalidFleetRecordsAreRejected() throws Exception {
        assertTrue(json(result).path("fieldErrors").has("uniqueSerial"));
        assertTrue(json(secondResult).path("fieldErrors").has("batteryCapacity"));
        assertTrue(json(thirdResult).path("fieldErrors").has("maxLoad"));
        assertTrue(json(fourthResult).path("fieldErrors").has("autonomy"));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from vehicle where unique_serial = ?", Integer.class, fixture.vehicleSerial()));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from vehicle_type
                where name like ?
                """, Integer.class, fixture.municipalityName() + "-invalid-type-%"));
    }

    @When("the worker reserves the vehicle then starts and ends a trip")
    public void moveVehicleThroughLifecycle() throws Exception {
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 80.0, Instant.now());
        result = mockMvc.perform(post("/reservations/immediate")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isCreated())
                .andReturn();
        long reservationId = json(result).path("id").asLong();
        assertEquals("RESERVED", vehicleStatus());
        secondResult = mockMvc.perform(post("/trips")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        assertEquals("IN_USE", vehicleStatus());
        thirdResult = mockMvc.perform(post("/trips/{id}/end", json(secondResult).path("id").asLong())
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.destinationHubId() + "}"))
                .andExpect(status().isOk())
                .andReturn();
        fourthResult = mockMvc.perform(get("/vehicles/{id}/status-history", fixture.vehicleId())
                        .session(fixture.operatorSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("the recorded lifecycle includes reserved in-use and available states")
    public void verifyLifecycleHistory() throws Exception {
        assertEquals("AVAILABLE", vehicleStatus());
        assertEquals(fixture.destinationHubId(), jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, fixture.vehicleId()));
        assertEquals("PAST", jdbc.queryForObject(
                "select status from trip where id = ?", String.class, json(thirdResult).path("id").asLong()));
        JsonNode events = json(fourthResult).path("content");
        assertTrue(hasTransition(events, "AVAILABLE", "RESERVED"));
        assertTrue(hasTransition(events, "RESERVED", "IN_USE"));
        assertTrue(hasTransition(events, "IN_USE", "AVAILABLE"));
    }

    @When("the operator attempts to revive retired and maintenance vehicles")
    public void rejectRevivalOfRetiredAndMaintenanceVehicles() throws Exception {
        jdbc.update("update vehicle set status = 'OUT_OF_SERVICE' where id = ?", fixture.vehicleId());
        long maintenanceTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-maintenance-type", 500, 60, 48);
        maintenanceVehicleId = insertVehicle("MT-MAINTENANCE-" + UUID.randomUUID(), maintenanceTypeId,
                fixture.originHubId(), fixture.municipalityId(), "MAINTENANCE", true, false, 80.0, false);
        result = putVehicleStatusAvailable(fixture.vehicleId(), fixture.vehicleSerial(), fixture.vehicleTypeId());
        secondResult = putVehicleStatusAvailable(
                maintenanceVehicleId, "MT-MAINTENANCE-UNCHANGED", maintenanceTypeId);
        thirdResult = mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.originHubId())
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("both invalid transitions are rejected and neither vehicle is bookable")
    public void verifyInvalidLifecycleTransitionsAndBookability() throws Exception {
        assertTrue(json(result).path("message").asString().contains("OUT_OF_SERVICE -> AVAILABLE"));
        assertTrue(json(secondResult).path("message").asString().contains("MAINTENANCE -> AVAILABLE"));
        assertEquals("OUT_OF_SERVICE", vehicleStatus());
        assertEquals("MAINTENANCE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, maintenanceVehicleId));
        assertFalse(thirdResult.getResponse().getContentAsString().contains(fixture.vehicleSerial()));
        assertFalse(thirdResult.getResponse().getContentAsString().contains("MT-MAINTENANCE-"));
    }

    @When("the operator transfers an in-use vehicle to missing and foreign hubs")
    public void rejectInvalidHubTransfers() throws Exception {
        long otherMunicipalityId = createMunicipality(fixture.municipalityName() + "-transfer-foreign");
        foreignHubId = createHub(otherMunicipalityId, "foreign-transfer-hub");
        jdbc.update("update vehicle set status = 'IN_USE' where id = ?", fixture.vehicleId());
        result = postTransfer(fixture.destinationHubId()).andExpect(status().isConflict()).andReturn();
        jdbc.update("update vehicle set status = 'AVAILABLE' where id = ?", fixture.vehicleId());
        secondResult = postTransfer(Long.MAX_VALUE).andExpect(status().isNotFound()).andReturn();
        thirdResult = postTransfer(foreignHubId).andExpect(status().isNotFound()).andReturn();
    }

    @Then("every rejected transfer leaves the vehicle at its original hub")
    public void verifyTransferFailuresLeaveOriginalAssignment() throws Exception {
        assertEquals(409, result.getResponse().getStatus());
        assertEquals(404, secondResult.getResponse().getStatus());
        assertEquals(404, thirdResult.getResponse().getStatus());
        assertEquals(fixture.originHubId(), jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, fixture.vehicleId()));
        assertEquals("AVAILABLE", vehicleStatus());
    }

    @When("the operator assigns one vehicle above the hub maximum")
    public void exceedHubMaximumAndQueryAlerts() throws Exception {
        jdbc.update("update hub set min_occupancy = 0, max_occupancy = 1 where id = ?",
                fixture.originHubId());
        result = mockMvc.perform(post("/vehicles")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"%s","vehicleTypeId":%d,"hubId":%d}
                                """.formatted("MT-OVER-MAX-" + UUID.randomUUID(),
                                fixture.vehicleTypeId(), fixture.originHubId())))
                .andExpect(status().isCreated())
                .andReturn();
        secondResult = mockMvc.perform(get("/alerts")
                        .session(fixture.operatorSession())
                        .param("hubId", Long.toString(fixture.originHubId()))
                        .param("type", "MAXIMUM")
                        .param("active", "true"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("an active maximum-capacity alert is stored and shown to the operator")
    public void verifyAboveMaximumAlertIsVisible() throws Exception {
        assertEquals(2, jdbc.queryForObject(
                "select count(*) from vehicle where hub_id = ? and deleted = false",
                Integer.class, fixture.originHubId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from occupancy_alert
                where hub_id = ? and limit_type = 'MAXIMUM' and cleared_at is null
                """, Integer.class, fixture.originHubId()));
        JsonNode alerts = json(secondResult);
        assertEquals(1, alerts.path("totalElements").asInt());
        assertEquals("MAXIMUM", alerts.path("content").get(0).path("limitType").asString());
        assertTrue(alerts.path("content").get(0).path("active").asBoolean());
        assertEquals(fixture.originHubId(), alerts.path("content").get(0).path("hub").path("id").asLong());
    }

    @When("the worker filters the hub fleet for load and autonomy")
    public void browseVehiclesWithOperationalRestrictions() throws Exception {
        jdbc.update("update municipality set min_reservation_battery_percent = 25 where id = ?",
                fixture.municipalityId());
        long lowBatteryTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-low-battery-type", 500, 60, 48);
        long pendingTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-pending-type", 500, 60, 48);
        long smallTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-small-type", 400, 15, 40);
        long restrictedTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-restricted-type", 800, 70, 50);
        jdbc.update("""
                insert into team_vehicle_type_restriction (municipality_id, team_id, vehicle_type_id)
                values (?, ?, ?)
                """, fixture.municipalityId(), fixture.teamId(), restrictedTypeId);
        insertVehicle("MT-BATTERY-LOW-" + UUID.randomUUID(), lowBatteryTypeId, fixture.originHubId(),
                fixture.municipalityId(), "AVAILABLE", true, false, 18.0, false);
        insertVehicle("MT-PENDING-MAINT-" + UUID.randomUUID(), pendingTypeId, fixture.originHubId(),
                fixture.municipalityId(), "AVAILABLE", true, false, 90.0, true);
        insertVehicle("MT-SMALL-LOAD-" + UUID.randomUUID(), smallTypeId, fixture.originHubId(),
                fixture.municipalityId(), "AVAILABLE", true, false, 90.0, false);
        insertVehicle("MT-TEAM-RESTRICTED-" + UUID.randomUUID(), restrictedTypeId, fixture.originHubId(),
                fixture.municipalityId(), "AVAILABLE", true, false, 90.0, false);
        result = mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.originHubId())
                        .session(fixture.workerSession())
                        .param("minLoad", "50")
                        .param("minAutonomy", "30"))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("only a suitable unrestricted vehicle with its specifications is returned")
    public void verifyBrowseFiltersAndRestrictions() throws Exception {
        JsonNode vehicles = json(result);
        assertEquals(1, vehicles.size());
        JsonNode vehicle = vehicles.get(0);
        assertEquals(fixture.vehicleSerial(), vehicle.path("uniqueSerial").asString());
        assertEquals(80.0, vehicle.path("batteryPercent").asDouble());
        assertEquals(60, vehicle.path("type").path("maxLoad").asInt());
        assertEquals(48, vehicle.path("type").path("autonomy").asInt());
        assertTrue(vehicle.path("available").asBoolean());
    }

    @When("the worker requests vehicles beyond available load and autonomy")
    public void requestRecommendationsWithUnmetRequirements() throws Exception {
        result = recommend(120, 12);
        secondResult = recommend(50, 100);
    }

    @Then("each recommendation response names the unmet requirement")
    public void verifyRecommendationUnmetRequirements() throws Exception {
        JsonNode loadResponse = json(result);
        assertEquals(0, loadResponse.path("vehicles").size());
        assertEquals("loadKg", loadResponse.path("unmet").get(0).asString());
        assertEquals("No available vehicle can carry 120 kg.", loadResponse.path("message").asString());
        JsonNode distanceResponse = json(secondResult);
        assertEquals(0, distanceResponse.path("vehicles").size());
        assertEquals("distanceKm", distanceResponse.path("unmet").get(0).asString());
        assertEquals("No available vehicle can cover 100 km.", distanceResponse.path("message").asString());
    }

    @When("the worker requests the best vehicle for a route with local restrictions")
    public void recommendBestUnrestrictedVehicle() throws Exception {
        long bestTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-best-type", 700, 55, 40);
        long largerTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-large-type", 900, 70, 70);
        long lowBatteryTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-recommend-low-type", 700, 56, 42);
        long pendingTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-recommend-pending-type", 700, 57, 43);
        long restrictedTypeId = createVehicleType(
                fixture.municipalityId(), fixture.municipalityName() + "-recommend-restricted-type", 700, 58, 44);
        restrictedTypeName = fixture.municipalityName() + "-recommend-restricted-type";
        jdbc.update("""
                insert into team_vehicle_type_restriction (municipality_id, team_id, vehicle_type_id)
                values (?, ?, ?)
                """, fixture.municipalityId(), fixture.teamId(), restrictedTypeId);
        bestRecommendationSerial = "MT-RECOMMEND-BEST-" + UUID.randomUUID();
        insertVehicle(bestRecommendationSerial, bestTypeId, fixture.originHubId(), fixture.municipalityId(),
                "AVAILABLE", true, false, 90.0, false);
        insertVehicle("MT-RECOMMEND-LARGE-" + UUID.randomUUID(), largerTypeId, fixture.originHubId(),
                fixture.municipalityId(), "AVAILABLE", true, false, 90.0, false);
        insertVehicle("MT-RECOMMEND-LOW-BATTERY-" + UUID.randomUUID(), lowBatteryTypeId,
                fixture.originHubId(), fixture.municipalityId(), "AVAILABLE", true, false, 18.0, false);
        insertVehicle("MT-RECOMMEND-PENDING-" + UUID.randomUUID(), pendingTypeId, fixture.originHubId(),
                fixture.municipalityId(), "AVAILABLE", true, false, 90.0, true);
        insertVehicle("MT-RECOMMEND-RESTRICTED-" + UUID.randomUUID(), restrictedTypeId,
                fixture.originHubId(), fixture.municipalityId(), "AVAILABLE", true, false, 90.0, false);
        result = recommend(50, 12);
    }

    @Then("the most suitable eligible vehicle ranks first with its specifications")
    public void verifyRecommendationRankingAndEligibility() throws Exception {
        JsonNode recommendations = json(result).path("vehicles");
        assertEquals(3, recommendations.size());
        assertEquals(bestRecommendationSerial, recommendations.get(0).path("uniqueSerial").asString());
        assertEquals(55, recommendations.get(0).path("maxLoadKg").asInt());
        assertEquals(40, recommendations.get(0).path("autonomyKm").asInt());
        assertEquals(fixture.vehicleSerial(), recommendations.get(1).path("uniqueSerial").asString());
        assertEquals(60, recommendations.get(1).path("maxLoadKg").asInt());
        assertEquals(48, recommendations.get(1).path("autonomyKm").asInt());
        assertFalse(result.getResponse().getContentAsString().contains("MT-RECOMMEND-LOW-BATTERY-"));
        assertFalse(result.getResponse().getContentAsString().contains("MT-RECOMMEND-PENDING-"));
        assertFalse(result.getResponse().getContentAsString().contains("MT-RECOMMEND-RESTRICTED-"));
        assertFalse(result.getResponse().getContentAsString().contains(restrictedTypeName));
        assertEquals(0, json(result).path("unmet").size());
    }

    private MvcResult postInvalidVehicleType(String invalidField, int batteryCapacity, int maxLoad, int autonomy)
            throws Exception {
        String name = fixture.municipalityName() + "-invalid-type-" + invalidField;
        return mockMvc.perform(post("/vehicle-types")
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","batteryCapacity":%d,"maxLoad":%d,"autonomy":%d}
                                """.formatted(name, batteryCapacity, maxLoad, autonomy)))
                .andExpect(status().isBadRequest())
                .andReturn();
    }

    private MvcResult putVehicleStatusAvailable(long vehicleId, String serial, long typeId) throws Exception {
        return mockMvc.perform(put("/vehicles/{id}", vehicleId)
                        .session(fixture.operatorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"%s","vehicleTypeId":%d,"hubId":%d,"status":"AVAILABLE"}
                                """.formatted(serial, typeId, fixture.originHubId())))
                .andExpect(status().isConflict())
                .andReturn();
    }

    private org.springframework.test.web.servlet.ResultActions postTransfer(long targetHubId) throws Exception {
        return mockMvc.perform(post("/vehicles/{id}/transfer", fixture.vehicleId())
                .session(fixture.operatorSession())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"targetHubId\":" + targetHubId + "}"));
    }

    private MvcResult recommend(int loadKg, int distanceKm) throws Exception {
        return mockMvc.perform(post("/recommendations")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":%d,"loadKg":%d,"distanceKm":%d}
                                """.formatted(fixture.originHubId(), loadKg, distanceKm)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private long seedPastTrip(long userId, long vehicleId, long hubId) {
        Instant startedAt = Instant.now().minusSeconds(7_200);
        Instant endedAt = startedAt.plusSeconds(1_800);
        long reservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 'COMPLETED', 120, 25, 15) returning id
                """, Long.class, fixture.municipalityId(), vehicleId, userId, fixture.teamId(),
                Timestamp.from(startedAt), Timestamp.from(endedAt));
        return jdbc.queryForObject("""
                insert into trip (
                    municipality_id, reservation_id, vehicle_id, user_id, origin_hub_id,
                    end_hub_id, started_at, ended_at, distance_km, status
                ) values (?, ?, ?, ?, ?, ?, ?, ?, 3.5, 'PAST') returning id
                """, Long.class, fixture.municipalityId(), reservationId, vehicleId, userId,
                hubId, hubId, Timestamp.from(startedAt), Timestamp.from(endedAt));
    }

    private long seedTicket(long vehicleId, long actorId) {
        long ticketId = jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source
                ) values (?, ?, 'brake_failure', 'LOW', ?, 'OPEN', 'MANUAL') returning id
                """, Long.class, fixture.municipalityId(), vehicleId,
                Timestamp.from(Instant.now().plusSeconds(86_400)));
        jdbc.update("""
                insert into ticket_event (municipality_id, ticket_id, event_type, actor_id, new_status)
                values (?, ?, 'CREATED', ?, 'OPEN')
                """, fixture.municipalityId(), ticketId, actorId);
        return ticketId;
    }

    private long seedTicketWithIntervention(long vehicleId) {
        long ticketId = seedTicket(vehicleId, fixture.operatorId());
        jdbc.update("""
                insert into maintenance_ticket_intervention (
                    municipality_id, ticket_id, vehicle_id, intervention_type, notes,
                    performed_by_id, performed_at
                ) values (?, ?, ?, 'REPAIR', 'Recorded repair', ?, ?)
                """, fixture.municipalityId(), ticketId, vehicleId, fixture.technicianId(),
                Timestamp.from(Instant.now()));
        return ticketId;
    }

    private long createMunicipality(String name) {
        return jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, name);
    }

    private long createTeam(long municipalityId, String name) {
        return jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, name);
    }

    private long insertUser(long municipalityId, long teamId, String username, String role, String accountStatus) {
        return jdbc.queryForObject("""
                insert into app_user (
                    municipality_id, team_id, name, username, password_hash, role, status
                ) values (?, ?, ?, ?, ?, ?, ?) returning id
                """, Long.class, municipalityId, teamId, username, username,
                passwordEncoder.encode(fixture.password()), role, accountStatus);
    }

    private long createHub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 38.72, -9.14) returning id
                """, Long.class, municipalityId, name);
    }

    private long createVehicleType(long municipalityId, String name, int capacity, int load, int autonomy) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, name, capacity, load, autonomy, municipalityId);
    }

    private long insertVehicle(
            String serial,
            long typeId,
            long hubId,
            long municipalityId,
            String status,
            boolean active,
            boolean deleted,
            double batteryPercent,
            boolean pendingMaintenance) {
        return jdbc.queryForObject("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    battery_percent, pending_maintenance, municipality_id
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?) returning id
                """, Long.class, serial, typeId, hubId, status, active, deleted,
                batteryPercent, pendingMaintenance, municipalityId);
    }

    private String vehicleStatus() {
        return jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId());
    }

    private boolean hasTransition(JsonNode events, String fromStatus, String toStatus) {
        for (JsonNode event : events) {
            String from = event.path("fromStatus").isNull() ? null : event.path("fromStatus").asString();
            if (fromStatus.equals(from) && toStatus.equals(event.path("toStatus").asString())) {
                return true;
            }
        }
        return false;
    }

    private JsonNode json(MvcResult mvcResult) throws Exception {
        assertTrue(mvcResult != null, "an HTTP result must be captured for each scenario");
        return objectMapper.readTree(mvcResult.getResponse().getContentAsString());
    }
}
