package pt.ua.MovingTree.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.services.ReservationLifecycleScheduler;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Additional acceptance flows for US-09 through US-15. The steps in this class
 * intentionally use expressions distinct from the original user-story glue.
 */
public class UserStoryAlternativeSteps {
    private static final String SIMULATOR_KEY = "test-simulator-api-key";

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private BatteryTelemetryStore batteryStore;
    @Autowired private ReservationLifecycleScheduler lifecycleScheduler;
    @Autowired private ObjectMapper objectMapper;

    private AcceptanceFixture fixture;
    private AcceptanceFixture otherFixture;
    private MvcResult result;
    private long reservationId;
    private long tripId;
    private long otherWorkerId;
    private long otherTripId;
    private long movementId;
    private long foreignMovementId;

    @Given("a fresh municipality fixture is ready for lifecycle alternatives")
    public void prepareLifecycleFixture() {
        resetState();
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    @Given("a foreign tenant is ready for hub authorization checks")
    public void prepareForeignHubFixture() {
        resetState();
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
        otherFixture = AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    @Given("two fresh municipalities are ready for payment configuration isolation")
    public void preparePaymentConfigurationFixtures() {
        resetState();
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
        otherFixture = AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    @Given("two fresh municipalities are ready for payment history isolation")
    public void preparePaymentHistoryFixtures() {
        resetState();
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
        otherFixture = AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    @Given("two fresh municipalities are ready for simulator registry association checks")
    public void prepareRegistryFixtures() {
        resetState();
        fixture = AcceptanceFixture.create(jdbc, passwordEncoder);
        otherFixture = AcceptanceFixture.create(jdbc, passwordEncoder);
    }

    @When("Paulo schedules a future reservation and its window opens")
    public void scheduleReservationAndOpenWindow() throws Exception {
        seedBattery(fixture);
        Instant start = Instant.now().plus(Duration.ofHours(2)).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        Instant end = start.plus(Duration.ofMinutes(60));
        result = mockMvc.perform(post("/reservations")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduledReservationBody(fixture.vehicleId(), start, end)))
                .andExpect(status().isCreated())
                .andReturn();
        reservationId = json(result).path("id").asLong();
        lifecycleScheduler.synchronize(start);
    }

    @Then("the reservation snapshot and scheduled vehicle transition are recorded")
    public void verifyScheduledReservationTransition() throws Exception {
        JsonNode reservation = json(result);
        assertEquals("CONFIRMED", reservation.path("status").asString());
        assertEquals(fixture.workerId(), reservation.path("userId").asLong());
        assertEquals(fixture.teamId(), reservation.path("teamId").asLong());
        assertEquals(120, reservation.path("maxDurationMinutesSnapshot").asInt());
        assertEquals(25, reservation.path("minBatteryPercentSnapshot").asInt());
        assertEquals(15, reservation.path("pickupWindowMinutesSnapshot").asInt());
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle_status_event
                where vehicle_id = ? and to_status = 'RESERVED'
                  and reason = 'Reservation window started'
                """, Integer.class, fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'CONFIRMED' and occurred_at is not null
                """, Integer.class, reservationId));
    }

    @When("two field workers request the same immediate vehicle use together")
    public void requestImmediateUseConcurrently() throws Exception {
        seedBattery(fixture);
        otherWorkerId = createWorker(fixture, "parallel-worker");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch begin = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<ConcurrentResponse> first = executor.submit(() ->
                    postImmediateAtBarrier(fixture.workerSession(), ready, begin));
            Future<ConcurrentResponse> second = executor.submit(() ->
                    postImmediateAtBarrier(
                            fixture.session(AppUserRole.FIELD_WORKER, otherWorkerId), ready, begin));
            assertTrue(ready.await(5, TimeUnit.SECONDS), "both workers should reach the request barrier");
            begin.countDown();
            ConcurrentResponse firstResponse = first.get(15, TimeUnit.SECONDS);
            ConcurrentResponse secondResponse = second.get(15, TimeUnit.SECONDS);
            assertEquals(1, countStatus(firstResponse, secondResponse, 201));
            assertEquals(1, countStatus(firstResponse, secondResponse, 409));
            ConcurrentResponse conflict = firstResponse.status() == 409 ? firstResponse : secondResponse;
            assertEquals("Vehicle already has a reservation for the requested period",
                    json(conflict.body()).path("message").asString());
        } finally {
            begin.countDown();
            executor.shutdownNow();
        }
    }

    @Then("only one request is confirmed and the other receives a conflict")
    public void verifyConcurrentReservationConflict() {
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation
                where vehicle_id = ? and status = 'CONFIRMED'
                """, Integer.class, fixture.vehicleId()));
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
    }

    @When("Paulo requests a vehicle below the configured battery threshold")
    public void requestVehicleBelowBatteryThreshold() throws Exception {
        jdbc.update("update municipality set min_reservation_battery_percent = 25 where id = ?",
                fixture.municipalityId());
        batteryStore.update(fixture.municipalityName(), fixture.vehicleSerial(), 20.0, Instant.now());
        Instant start = Instant.now().plus(Duration.ofMinutes(30))
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        result = mockMvc.perform(post("/reservations")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduledReservationBody(
                                fixture.vehicleId(), start, start.plus(Duration.ofMinutes(30)))))
                .andExpect(status().isUnprocessableEntity())
                .andReturn();
    }

    @Then("the battery rule explains the rejection and no reservation is stored")
    public void verifyBatteryRuleRejection() throws Exception {
        assertEquals("Minimum battery rule violated: battery is below 25%",
                json(result).path("fieldErrors").path("reason").asString());
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, fixture.vehicleId()));
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
    }

    @When("Paulo cancels an unstarted reservation with a held deposit")
    public void cancelReservationWithDeposit() throws Exception {
        configurePayment(fixture, "10.00", "0.50");
        reservationId = createImmediateReservation(fixture, fixture.workerId());
        result = mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("the vehicle and deposit are released and cancellation history remains")
    public void verifyCancellationReleaseAndHistory() throws Exception {
        assertEquals("CANCELLED", json(result).path("status").asString());
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_RELEASE'
                  and amount = -10.00 and test_transaction = true
                """, Integer.class, reservationId));
        JsonNode history = json(mockMvc.perform(get("/reservations/{id}/history", reservationId)
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(2, history.path("content").size());
        assertEquals("CONFIRMED", history.path("content").get(0).path("status").asString());
        assertEquals("CANCELLED", history.path("content").get(1).path("status").asString());
        assertTrue(history.path("content").get(1).path("occurredAt").isString());
    }

    @When("the lifecycle check passes a reservation pickup deadline")
    public void advancePastPickupDeadline() throws Exception {
        configurePayment(fixture, "10.00", "0.50");
        seedBattery(fixture);
        Instant start = Instant.now().plus(Duration.ofMinutes(1))
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        Instant end = start.plus(Duration.ofHours(1));
        result = mockMvc.perform(post("/reservations")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(scheduledReservationBody(fixture.vehicleId(), start, end)))
                .andExpect(status().isCreated())
                .andReturn();
        reservationId = json(result).path("id").asLong();
        lifecycleScheduler.synchronize(start);
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
        lifecycleScheduler.synchronize(start.plus(Duration.ofMinutes(16)));
    }

    @Then("the reservation expires with history and the vehicle is released")
    public void verifyReservationExpiryAndRelease() throws Exception {
        assertEquals("EXPIRED", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_RELEASE'
                  and amount = -10.00 and test_transaction = true
                """, Integer.class, reservationId));
        JsonNode history = json(mockMvc.perform(get("/reservations/{id}/history", reservationId)
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(2, history.path("content").size());
        assertEquals("CONFIRMED", history.path("content").get(0).path("status").asString());
        assertEquals("EXPIRED", history.path("content").get(1).path("status").asString());
        assertTrue(history.path("content").get(1).path("occurredAt").isString());
    }

    @When("Paulo tries to cancel a reservation with an active trip")
    public void cancelStartedReservation() throws Exception {
        reservationId = createImmediateReservation(fixture, fixture.workerId());
        tripId = startTrip(fixture, reservationId);
        result = mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(fixture.workerSession()))
                .andExpect(status().isConflict())
                .andReturn();
    }

    @Then("cancellation is rejected and the trip remains active")
    public void verifyCancellationRejectedAfterStart() throws Exception {
        assertEquals("Reservation cannot be cancelled after the trip has started",
                json(result).path("message").asString());
        assertEquals("IN_PROGRESS", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
        assertEquals("IN_USE", vehicleStatus(fixture.vehicleId()));
        assertEquals("ACTIVE", jdbc.queryForObject(
                "select status from trip where id = ?", String.class, tripId));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'CANCELLED'
                """, Integer.class, reservationId));
        JsonNode trips = json(mockMvc.perform(get("/trips").session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(1, trips.path("totalElements").asInt());
        assertEquals(tripId, trips.path("content").get(0).path("id").asLong());
        assertEquals("ACTIVE", trips.path("content").get(0).path("status").asString());
    }

    @When("Paulo starts a valid immediate reservation")
    public void startValidImmediateReservation() throws Exception {
        reservationId = createImmediateReservation(fixture, fixture.workerId());
        result = mockMvc.perform(post("/trips")
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        tripId = json(result).path("id").asLong();
    }

    @Then("the active trip metadata and in-use vehicle state are persisted")
    public void verifyStartedTripMetadata() throws Exception {
        JsonNode trip = json(result);
        assertEquals("ACTIVE", trip.path("status").asString());
        assertEquals(reservationId, trip.path("reservationId").asLong());
        assertEquals(fixture.vehicleId(), trip.path("vehicleId").asLong());
        assertEquals(fixture.vehicleSerial(), trip.path("vehicleCode").asString());
        assertEquals(fixture.workerId(), trip.path("userId").asLong());
        assertEquals(fixture.originHubId(), trip.path("originHubId").asLong());
        assertTrue(trip.path("startedAt").isString());
        assertTrue(trip.path("endedAt").isNull());
        assertEquals(0, trip.path("durationSeconds").asLong());
        assertEquals("IN_USE", vehicleStatus(fixture.vehicleId()));
        assertEquals("IN_PROGRESS", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
    }

    @When("Paulo retries the trip end at his authorized hub")
    public void rejectForeignHubThenEndAtLocalHub() throws Exception {
        reservationId = createImmediateReservation(fixture, fixture.workerId());
        tripId = startTrip(fixture, reservationId);
        mockMvc.perform(post("/trips/{id}/end", tripId)
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + otherFixture.destinationHubId() + "}"))
                .andExpect(status().isNotFound());
        assertEquals("ACTIVE", jdbc.queryForObject(
                "select status from trip where id = ?", String.class, tripId));
        assertEquals("IN_USE", vehicleStatus(fixture.vehicleId()));

        result = mockMvc.perform(post("/trips/{id}/end", tripId)
                        .session(fixture.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.destinationHubId() + "}"))
                .andExpect(status().isOk())
                .andReturn();
        otherWorkerId = createWorker(fixture, "destination-viewer");
    }

    @Then("the foreign hub is rejected and another worker sees the returned vehicle")
    public void verifyAuthorizedHubAndSecondWorkerAvailability() throws Exception {
        assertEquals("PAST", json(result).path("status").asString());
        assertEquals(fixture.destinationHubId(), json(result).path("endHubId").asLong());
        assertEquals(fixture.destinationHubId(), jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, fixture.vehicleId()));
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
        JsonNode available = json(mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.destinationHubId())
                        .session(fixture.session(AppUserRole.FIELD_WORKER, otherWorkerId)))
                .andExpect(status().isOk())
                .andReturn());
        assertTrue(available.toString().contains(fixture.vehicleSerial()),
                "the second worker should see the returned vehicle at the destination hub");
    }

    @When("Paulo opens his filtered active and past trip history")
    public void listFilteredOwnTrips() throws Exception {
        otherWorkerId = createWorker(fixture, "history-other-worker");
        TripFixture active = insertTrip(
                fixture, fixture.workerId(), "IN_PROGRESS", "ACTIVE",
                Instant.parse("2030-01-08T10:00:00Z"), fixture.originHubId(), null);
        TripFixture past = insertTrip(
                fixture, fixture.workerId(), "COMPLETED", "PAST",
                Instant.parse("2030-01-05T10:00:00Z"), fixture.originHubId(), fixture.destinationHubId());
        TripFixture anotherWorkersTrip = insertTrip(
                fixture, otherWorkerId, "COMPLETED", "PAST",
                Instant.parse("2030-01-06T10:00:00Z"), fixture.originHubId(), fixture.destinationHubId());
        reservationId = past.reservationId();
        tripId = active.tripId();
        otherTripId = anotherWorkersTrip.tripId();
        result = mockMvc.perform(get("/trips").session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("only his matching trips and their active or past states are returned")
    public void verifyOwnTripHistoryAndFilters() throws Exception {
        JsonNode allMine = json(result);
        assertEquals(2, allMine.path("totalElements").asInt());
        assertEquals(tripId, allMine.path("content").get(0).path("id").asLong());
        assertEquals("ACTIVE", allMine.path("content").get(0).path("status").asString());
        assertEquals("PAST", allMine.path("content").get(1).path("status").asString());
        assertNotEquals(otherTripId, allMine.path("content").get(0).path("id").asLong());
        assertNotEquals(otherTripId, allMine.path("content").get(1).path("id").asLong());

        JsonNode filtered = json(mockMvc.perform(get("/trips")
                        .session(fixture.workerSession())
                        .param("status", "PAST")
                        .param("from", "2030-01-01T00:00:00Z")
                        .param("to", "2030-01-06T00:00:00Z")
                        .param("hubId", Long.toString(fixture.destinationHubId())))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(1, filtered.path("totalElements").asInt());
        assertEquals(1, filtered.path("content").size());
        assertEquals("PAST", filtered.path("content").get(0).path("status").asString());
        assertEquals(fixture.destinationHubId(), filtered.path("content").get(0).path("hubId").asLong());
        assertEquals("2030-01-05T10:00:00Z", filtered.path("content").get(0).path("startAt").asString());
    }

    @When("Paulo opens the charges for a completed trip")
    public void openCompletedTripCharges() throws Exception {
        TripFixture past = insertTrip(
                fixture, fixture.workerId(), "COMPLETED", "PAST",
                Instant.parse("2030-02-05T10:00:00Z"), fixture.originHubId(), fixture.destinationHubId());
        tripId = past.tripId();
        jdbc.update("update reservation set deposit_charge = ?, overtime_charge = ? where id = ?",
                new BigDecimal("12.50"), new BigDecimal("3.25"), past.reservationId());
        result = mockMvc.perform(get("/trips/{id}/charges", tripId)
                        .session(fixture.workerSession()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("the separate charge amounts and their total are returned")
    public void verifyTripChargeBreakdown() throws Exception {
        JsonNode charges = json(result);
        assertEquals(tripId, charges.path("tripId").asLong());
        assertEquals(12.50, charges.path("deposit").asDouble(), 0.001);
        assertEquals(3.25, charges.path("overtime").asDouble(), 0.001);
        assertEquals(15.75, charges.path("total").asDouble(), 0.001);
    }

    @When("Francisca changes payment values for her municipality")
    public void updateOneMunicipalityPaymentValues() throws Exception {
        JsonNode otherBefore = json(mockMvc.perform(get("/municipalities/me/payment-config")
                        .session(otherFixture.administratorSession()))
                .andExpect(status().isOk())
                .andReturn());
        configurePayment(fixture, "17.50", "0.75");
        result = mockMvc.perform(get("/municipalities/me/payment-config")
                        .session(fixture.administratorSession()))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode otherAfter = json(mockMvc.perform(get("/municipalities/me/payment-config")
                        .session(otherFixture.administratorSession()))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(otherBefore.path("depositAmount").decimalValue(),
                otherAfter.path("depositAmount").decimalValue());
        assertEquals(otherBefore.path("overtimeRatePerMinute").decimalValue(),
                otherAfter.path("overtimeRatePerMinute").decimalValue());
    }

    @Then("her configuration changes without altering the other municipality")
    public void verifyMunicipalPaymentConfigurationIsolation() throws Exception {
        assertEquals(0, json(result).path("depositAmount").decimalValue().compareTo(new BigDecimal("17.50")));
        assertEquals(0, json(result).path("overtimeRatePerMinute").decimalValue().compareTo(new BigDecimal("0.75")));
        assertNotNull(otherFixture);
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from municipality
                where id = ? and deposit_amount = ? and overtime_rate_per_minute = ?
                """, Integer.class, fixture.municipalityId(),
                new BigDecimal("17.50"), new BigDecimal("0.75")));
    }

    @When("Paulo starts a use with a configured deposit")
    public void startUseWithConfiguredDeposit() throws Exception {
        configurePayment(fixture, "10.00", "0.50");
        reservationId = createImmediateReservation(fixture, fixture.workerId());
    }

    @Then("the test ledger identifies the worker team and vehicle account association")
    public void verifyTestDepositTeamAccountAssociation() {
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry movement
                join team_payment_account account
                  on account.id = movement.team_account_id
                 and account.team_id = movement.team_id
                 and account.municipality_id = movement.municipality_id
                where movement.reservation_id = ?
                  and movement.municipality_id = ? and movement.team_id = ?
                  and movement.worker_id = ? and movement.vehicle_id = ?
                  and movement.entry_type = 'DEPOSIT_HOLD'
                  and movement.amount = 10.00 and movement.test_transaction = true
                """, Integer.class, reservationId, fixture.municipalityId(), fixture.teamId(),
                fixture.workerId(), fixture.vehicleId()));
    }

    @When("Francisca filters payment movements for one team and period")
    public void filterPaymentMovementsForTeamAndPeriod() throws Exception {
        long selectedAccount = createPaymentAccount(fixture, fixture.teamId());
        long otherTeamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, ?) returning id
                """, Long.class, fixture.municipalityId(), fixture.municipalityName() + "-second-team");
        long otherTeamWorkerId = createWorkerForTeam(fixture, otherTeamId, "second-team-worker");
        long otherTeamAccount = createPaymentAccount(fixture, otherTeamId);
        long foreignAccount = createPaymentAccount(otherFixture, otherFixture.teamId());
        Instant from = Instant.parse("2026-03-01T00:00:00Z");
        Instant to = Instant.parse("2026-04-01T00:00:00Z");
        movementId = insertPaymentMovement(
                fixture, selectedAccount, fixture.teamId(), fixture.workerId(), from.plusSeconds(60), "12.50");
        insertPaymentMovement(
                fixture, otherTeamAccount, otherTeamId, otherTeamWorkerId, from.plusSeconds(120), "20.00");
        insertPaymentMovement(
                fixture, selectedAccount, fixture.teamId(), fixture.workerId(), to.plusSeconds(60), "30.00");
        foreignMovementId = insertPaymentMovement(
                otherFixture, foreignAccount, otherFixture.teamId(), otherFixture.workerId(),
                from.plusSeconds(180), "99.00");

        result = mockMvc.perform(get("/payments")
                        .session(fixture.administratorSession())
                        .param("teamId", Long.toString(fixture.teamId()))
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("only matching local movements and authorized test details are visible")
    public void verifyPaymentHistoryFiltersAndTenantBoundary() throws Exception {
        JsonNode selected = json(result);
        assertEquals(1, selected.path("totalElements").asInt());
        assertEquals(fixture.teamId(), selected.path("content").get(0).path("teamId").asLong());
        assertEquals(fixture.workerId(), selected.path("content").get(0).path("workerId").asLong());
        assertEquals(fixture.vehicleSerial(), selected.path("content").get(0).path("vehicleSerial").asString());
        assertEquals("DEPOSIT_HOLD", selected.path("content").get(0).path("type").asString());
        assertEquals(12.50, selected.path("content").get(0).path("amount").asDouble(), 0.001);
        assertTrue(selected.path("content").get(0).path("testTransaction").asBoolean());

        JsonNode detail = json(mockMvc.perform(get("/payments/{id}", movementId)
                        .session(fixture.administratorSession()))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(movementId, detail.path("id").asLong());
        assertEquals("DEPOSIT_HOLD", detail.path("type").asString());
        assertTrue(detail.path("testTransaction").asBoolean());
        assertEquals(fixture.municipalityName() + "-parks", detail.path("teamName").asString());

        JsonNode otherTeamFiltered = json(mockMvc.perform(get("/payments")
                        .session(fixture.administratorSession())
                        .param("teamId", Long.toString(otherFixture.teamId()))
                        .param("from", "2026-03-01T00:00:00Z")
                        .param("to", "2026-04-01T00:00:00Z"))
                .andExpect(status().isOk())
                .andReturn());
        assertEquals(0, otherTeamFiltered.path("totalElements").asInt());
        mockMvc.perform(get("/payments/{id}", foreignMovementId)
                        .session(fixture.administratorSession()))
                .andExpect(status().isNotFound());
    }

    @When("the authenticated simulator registry is read")
    public void readAuthenticatedSimulatorRegistry() throws Exception {
        result = mockMvc.perform(get("/internal/simulator/fleet")
                        .header("X-Simulator-Api-Key", SIMULATOR_KEY))
                .andExpect(status().isOk())
                .andReturn();
    }

    @Then("each fixture vehicle is associated with its own municipality and hub")
    public void verifyRegistryMunicipalityAssociations() throws Exception {
        JsonNode vehicles = json(result).path("vehicles");
        Map<String, JsonNode> bySerial = new HashMap<>();
        for (JsonNode vehicle : vehicles) {
            bySerial.put(vehicle.path("serial").asString(), vehicle);
        }
        JsonNode first = bySerial.get(fixture.vehicleSerial());
        JsonNode second = bySerial.get(otherFixture.vehicleSerial());
        assertNotNull(first, "registry should include the first fixture vehicle");
        assertNotNull(second, "registry should include the second fixture vehicle");
        assertEquals(fixture.municipalityName(), first.path("municipality").asString());
        assertEquals(otherFixture.municipalityName(), second.path("municipality").asString());
        assertEquals(fixture.municipalityName() + "-central", first.path("hub").asString());
        assertEquals(otherFixture.municipalityName() + "-central", second.path("hub").asString());
    }

    private void resetState() {
        fixture = null;
        otherFixture = null;
        result = null;
        reservationId = 0;
        tripId = 0;
        otherWorkerId = 0;
        otherTripId = 0;
        movementId = 0;
        foreignMovementId = 0;
    }

    private void seedBattery(AcceptanceFixture target) {
        batteryStore.update(target.municipalityName(), target.vehicleSerial(), 80.0, Instant.now());
    }

    private String scheduledReservationBody(long vehicleId, Instant start, Instant end) {
        return """
                {"vehicleId":%d,"startAt":"%s","endAt":"%s"}
                """.formatted(vehicleId, start, end);
    }

    private long createImmediateReservation(AcceptanceFixture target, long userId) throws Exception {
        seedBattery(target);
        MvcResult created = mockMvc.perform(post("/reservations/immediate")
                        .session(target.session(AppUserRole.FIELD_WORKER, userId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + target.vehicleId() + ",\"durationMinutes\":30}"))
                .andExpect(status().isCreated())
                .andReturn();
        return json(created).path("id").asLong();
    }

    private long startTrip(AcceptanceFixture target, long targetReservationId) throws Exception {
        MvcResult started = mockMvc.perform(post("/trips")
                        .session(target.workerSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + targetReservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        return json(started).path("id").asLong();
    }

    private void configurePayment(AcceptanceFixture target, String deposit, String overtime) throws Exception {
        mockMvc.perform(put("/municipalities/me/payment-config")
                        .session(target.administratorSession())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"depositAmount":%s,"overtimeRatePerMinute":%s}
                                """.formatted(deposit, overtime)))
                .andExpect(status().isOk());
    }

    private long createWorker(AcceptanceFixture target, String label) {
        return createWorkerForTeam(target, target.teamId(), label);
    }

    private long createWorkerForTeam(AcceptanceFixture target, long teamId, String label) {
        String username = target.municipalityName() + "-" + label + "-" + UUID.randomUUID();
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'acceptance-hash', 'FIELD_WORKER', 'ACTIVE')
                returning id
                """, Long.class, target.municipalityId(), teamId, label, username);
    }

    private ConcurrentResponse postImmediateAtBarrier(
            MockHttpSession session, CountDownLatch ready, CountDownLatch begin) throws Exception {
        ready.countDown();
        if (!begin.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting for concurrent reservation start");
        }
        MvcResult response = mockMvc.perform(post("/reservations/immediate")
                        .session(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":30}"))
                .andReturn();
        return new ConcurrentResponse(
                response.getResponse().getStatus(), response.getResponse().getContentAsString());
    }

    private int countStatus(ConcurrentResponse first, ConcurrentResponse second, int expectedStatus) {
        return (first.status() == expectedStatus ? 1 : 0) + (second.status() == expectedStatus ? 1 : 0);
    }

    private TripFixture insertTrip(
            AcceptanceFixture target,
            long userId,
            String reservationStatus,
            String tripStatus,
            Instant start,
            long originHubId,
            Long endHubId) {
        Instant end = start.plus(Duration.ofHours(1));
        long targetReservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, ?, ?, ?, 120, 25, 15)
                returning id
                """, Long.class, target.municipalityId(), target.vehicleId(), userId, target.teamId(),
                OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(end, ZoneOffset.UTC), reservationStatus);
        long targetTripId = jdbc.queryForObject("""
                insert into trip (
                    municipality_id, reservation_id, vehicle_id, user_id, origin_hub_id, end_hub_id,
                    started_at, ended_at, distance_km, status)
                values (?, ?, ?, ?, ?, ?, ?, ?, 0, ?)
                returning id
                """, Long.class, target.municipalityId(), targetReservationId, target.vehicleId(), userId,
                originHubId, endHubId, Timestamp.from(start),
                endHubId == null ? null : Timestamp.from(end), tripStatus);
        return new TripFixture(targetReservationId, targetTripId);
    }

    private long createPaymentAccount(AcceptanceFixture target, long teamId) {
        return jdbc.queryForObject("""
                insert into team_payment_account (municipality_id, team_id)
                values (?, ?) returning id
                """, Long.class, target.municipalityId(), teamId);
    }

    private long insertPaymentMovement(
            AcceptanceFixture target,
            long accountId,
            long teamId,
            long workerId,
            Instant occurredAt,
            String amount) {
        return jdbc.queryForObject("""
                insert into ledger_entry (
                    municipality_id, team_account_id, team_id, worker_id, vehicle_id,
                    entry_type, amount, test_transaction, rule_snapshot, created_at)
                values (?, ?, ?, ?, ?, 'DEPOSIT_HOLD', ?, true, '{"source":"acceptance"}'::jsonb, ?)
                returning id
                """, Long.class, target.municipalityId(), accountId, teamId, workerId, target.vehicleId(),
                new BigDecimal(amount), Timestamp.from(occurredAt));
    }

    private String vehicleStatus(long vehicleId) {
        return jdbc.queryForObject("select status from vehicle where id = ?", String.class, vehicleId);
    }

    private JsonNode json(MvcResult mvcResult) throws Exception {
        return objectMapper.readTree(mvcResult.getResponse().getContentAsString());
    }

    private JsonNode json(String body) throws Exception {
        return objectMapper.readTree(body);
    }

    private record ConcurrentResponse(int status, String body) {
    }

    private record TripFixture(long reservationId, long tripId) {
    }
}
