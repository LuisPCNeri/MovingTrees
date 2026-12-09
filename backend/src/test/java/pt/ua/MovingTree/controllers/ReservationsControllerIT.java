package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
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
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.ReservationLifecycleScheduler;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.services.telemetry.TelemetryMessageParser;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "reservation.scheduler.fixed-delay-ms=3600000")
@DisplayName("Reservation controller integration tests")
class ReservationsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private ReservationLifecycleScheduler lifecycleScheduler;
    @Autowired
    private TelemetryMessageParser telemetryMessageParser;
    @Autowired
    private BatteryTelemetryStore batteryTelemetryStore;

    @Test
    @DisplayName("Creates a scheduled reservation with a municipal rule snapshot")
    @Requirement({"MT-37", "MT-50"})
    void createsScheduledReservation() throws Exception {
        Fixture fixture = fixture("created");
        Instant start = futureStart();

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.vehicleId").value(fixture.vehicleId()))
                .andExpect(jsonPath("$.userId").value(fixture.userId()))
                .andExpect(jsonPath("$.teamId").value(fixture.teamId()))
                .andExpect(jsonPath("$.maxDurationMinutesSnapshot").value(120))
                .andExpect(jsonPath("$.minBatteryPercentSnapshot").value(25))
                .andExpect(jsonPath("$.pickupWindowMinutesSnapshot").value(15))
                .andExpect(jsonPath("$.pickupDeadline").value(start.plusSeconds(900).toString()))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation
                where vehicle_id = ? and start_at = ? and end_at = ?
                  and max_duration_minutes_snapshot = 120 and min_battery_percent_snapshot = 25
                """, Integer.class, fixture.vehicleId(),
                OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(start.plus(Duration.ofHours(1)), ZoneOffset.UTC)));
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Keeps the municipal rules applied when the reservation was created")
    @Requirement({"MT-37", "MT-50"})
    void keepsMunicipalRuleSnapshotAfterPolicyChanges() throws Exception {
        Fixture fixture = fixture("snapshot");
        jdbc.update("""
                update municipality
                set max_reservation_duration_minutes = 90, min_reservation_battery_percent = 30,
                    reservation_pickup_window_minutes = 20
                where id = ?
                """, fixture.municipalityId());
        Instant start = futureStart();

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofMinutes(90)))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maxDurationMinutesSnapshot").value(90))
                .andExpect(jsonPath("$.minBatteryPercentSnapshot").value(30))
                .andExpect(jsonPath("$.pickupWindowMinutesSnapshot").value(20))
                .andExpect(jsonPath("$.pickupDeadline").value(start.plusSeconds(1_200).toString()));

        jdbc.update("""
                update municipality
                set max_reservation_duration_minutes = 180, min_reservation_battery_percent = 10,
                    reservation_pickup_window_minutes = 5
                where id = ?
                """, fixture.municipalityId());

        assertEquals(90, jdbc.queryForObject("""
                select max_duration_minutes_snapshot from reservation where vehicle_id = ?
                """, Integer.class, fixture.vehicleId()));
        assertEquals(30, jdbc.queryForObject("""
                select min_battery_percent_snapshot from reservation where vehicle_id = ?
                """, Integer.class, fixture.vehicleId()));
        assertEquals(20, jdbc.queryForObject("""
                select pickup_window_minutes_snapshot from reservation where vehicle_id = ?
                """, Integer.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Returns conflict when the requested interval overlaps an existing reservation")
    @Requirement("MT-37")
    void returnsConflictForOverlappingReservation() throws Exception {
        Fixture fixture = fixture("conflict");
        Instant start = futureStart();
        String body = request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)));
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start.plusSeconds(60), start.plus(Duration.ofHours(1)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        "Vehicle already has a reservation for the requested period"));
    }

    @Test
    @DisplayName("Returns an unprocessable entity with the minimum battery rule reason")
    @Requirement({"MT-37", "MT-45", "MT-50"})
    void returnsRuleViolationReason() throws Exception {
        Fixture fixture = fixture("battery", false);
        sendBatteryLevel(fixture, 24.0, Instant.now().minusSeconds(1));
        Instant start = futureStart();

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Minimum battery rule violated: battery is below 25%"));
    }

    @Test
    @DisplayName("Uses the newest simulator battery reading and ignores older readings")
    @Requirement({"MT-37", "MT-45"})
    void keepsNewestSimulatorBatteryReading() {
        Fixture fixture = fixture("battery-order", false);
        Instant newest = Instant.now().minusSeconds(1).truncatedTo(java.time.temporal.ChronoUnit.MICROS);
        sendBatteryLevel(fixture, 24.75, newest);
        sendBatteryLevel(fixture, 92.0, newest.minusSeconds(1));

        var reading = batteryTelemetryStore
                .latest(fixture.municipalityName(), fixture.vehicleSerial())
                .orElseThrow();
        assertEquals(24.75, reading.level());
        assertEquals(newest, reading.reportedAt());
    }

    @Test
    @DisplayName("Returns a rule violation when no simulator battery reading exists")
    @Requirement({"MT-37", "MT-45"})
    void returnsViolationWithoutSimulatorBatteryReading() throws Exception {
        Fixture fixture = fixture("missing-battery", false);
        Instant start = futureStart();

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Minimum battery rule violated: no battery reading has been received from the simulator"));
    }

    @Test
    @DisplayName("Returns forbidden for a caller without the field worker role")
    void returnsForbiddenForWrongRole() throws Exception {
        Fixture fixture = fixture("forbidden");
        Instant start = futureStart();

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FLEET_OPERATOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Changes vehicle status when a scheduled reservation window starts and ends")
    @Requirement({"MT-32", "MT-37"})
    void changesVehicleStatusAtReservationWindowBoundaries() throws Exception {
        Fixture fixture = fixture("window");
        Instant start = Instant.parse("2030-01-01T10:00:00Z");
        Instant end = start.plus(Duration.ofHours(1));
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, end)))
                .andExpect(status().isCreated());

        lifecycleScheduler.synchronize(start);
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle_status_event
                where vehicle_id = ? and to_status = 'RESERVED' and reason = 'Reservation window started'
                """, Integer.class, fixture.vehicleId()));

        lifecycleScheduler.synchronize(end);
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
        assertEquals("EXPIRED", jdbc.queryForObject(
                "select status from reservation where vehicle_id = ?", String.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Concurrent overlapping requests confirm one and conflict the other")
    @Requirement("MT-37")
    void parallelRequestsLeaveOneConfirmedReservation() throws Exception {
        Fixture fixture = fixture("parallel");
        Instant start = futureStart();
        String body = request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)));
        assertOneCreatedAndOneConflict(fixture, "/reservations", body);
    }

    @Test
    @DisplayName("Concurrent immediate requests confirm one and conflict the other")
    @Requirement("MT-37")
    void parallelImmediateRequestsLeaveOneConfirmedReservation() throws Exception {
        Fixture fixture = fixture("parallel-immediate");
        assertOneCreatedAndOneConflict(fixture, "/reservations/immediate", immediateRequest(fixture.vehicleId(), 45));
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Starts an immediate use from now for the requested duration and reserves the vehicle")
    @Requirement("MT-37")
    void startsImmediateUseAndReservesVehicle() throws Exception {
        Fixture fixture = fixture("immediate-ok");
        Instant before = Instant.now();

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 45)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.vehicleId").value(fixture.vehicleId()))
                .andExpect(jsonPath("$.userId").value(fixture.userId()))
                .andExpect(jsonPath("$.teamId").value(fixture.teamId()))
                .andExpect(jsonPath("$.startAt").isNotEmpty())
                .andExpect(jsonPath("$.endAt").isNotEmpty())
                .andExpect(jsonPath("$.pickupDeadline").isNotEmpty())
                .andExpect(jsonPath("$.maxDurationMinutesSnapshot").value(120))
                .andExpect(jsonPath("$.minBatteryPercentSnapshot").value(25))
                .andExpect(jsonPath("$.pickupWindowMinutesSnapshot").value(15));

        Instant after = Instant.now();
        OffsetDateTime startAt = jdbc.queryForObject(
                "select start_at from reservation where vehicle_id = ?",
                OffsetDateTime.class, fixture.vehicleId());
        OffsetDateTime endAt = jdbc.queryForObject(
                "select end_at from reservation where vehicle_id = ?",
                OffsetDateTime.class, fixture.vehicleId());
        assertTrue(!startAt.toInstant().isBefore(before.minusSeconds(1))
                && !startAt.toInstant().isAfter(after.plusSeconds(1)));
        assertEquals(Duration.ofMinutes(45), Duration.between(startAt.toInstant(), endAt.toInstant()));
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle_status_event
                where vehicle_id = ? and to_status = 'RESERVED' and reason = 'Immediate use started'
                """, Integer.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Rejects immediate use that overlaps an existing future reservation")
    @Requirement("MT-37")
    void rejectsImmediateUseConflictingWithFutureReservation() throws Exception {
        Fixture fixture = fixture("immediate-future-conflict");
        Instant futureStart = Instant.now().plus(Duration.ofMinutes(30))
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), futureStart, futureStart.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 60)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Vehicle already has a reservation for the requested period"));

        assertEquals(1, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, fixture.vehicleId()));
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Allows immediate use that finishes before an existing future reservation begins")
    @Requirement("MT-37")
    void allowsImmediateUseEndingBeforeFutureReservation() throws Exception {
        Fixture fixture = fixture("immediate-before-future");
        Instant futureStart = Instant.now().plus(Duration.ofMinutes(60))
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), futureStart, futureStart.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 30)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertEquals(2, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, fixture.vehicleId()));
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Completes a stale ended reservation and allows starting immediate use")
    void allowsImmediateUseAfterExpiredReservationLeavesVehicleReserved() throws Exception {
        Fixture fixture = fixture("immediate-stale-reserved");
        Instant endedStart = Instant.now().minus(Duration.ofHours(2));
        Instant endedEnd = Instant.now().minus(Duration.ofMinutes(15));
        jdbc.update("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 120, 25, 15)
                """, fixture.municipalityId(), fixture.vehicleId(), fixture.userId(), fixture.teamId(),
                OffsetDateTime.ofInstant(endedStart, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(endedEnd, ZoneOffset.UTC));
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", fixture.vehicleId());

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 30)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ? and status = 'EXPIRED'",
                Integer.class, fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ? and status = 'CONFIRMED'",
                Integer.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Rejects immediate use when vehicle is already IN_USE and rolls back reservation")
    void rejectsImmediateUseWhenVehicleIsInUseWithoutPersistingReservation() throws Exception {
        Fixture fixture = fixture("immediate-in-use");
        jdbc.update("update vehicle set status = 'IN_USE' where id = ?", fixture.vehicleId());

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 30)))
                .andExpect(status().isConflict());

        assertEquals(0, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, fixture.vehicleId()));
        assertEquals("IN_USE", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Rejects immediate use exceeding the municipal maximum duration")
    @Requirement({"MT-37", "MT-50"})
    void rejectsImmediateUseExceedingMaxDuration() throws Exception {
        Fixture fixture = fixture("immediate-max-duration");

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 121)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Maximum duration rule violated: period exceeds 120 minutes"));
    }

    @Test
    @DisplayName("Rejects immediate use for non-field-worker callers and foreign vehicles")
    void rejectsImmediateUseForUnauthorizedCallerAndForeignVehicle() throws Exception {
        Fixture fixtureA = fixture("immediate-auth-a");
        Fixture fixtureB = fixture("immediate-auth-b");

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixtureA, AppUserRole.FLEET_OPERATOR))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixtureA.vehicleId(), 30)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixtureA, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixtureB.vehicleId(), 30)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Returns reservation details to its owner and same-municipality fleet operators")
    void returnsReservationDetailsForOwnerAndFleetOperator() throws Exception {
        Fixture fixture = fixture("details-owner");
        Instant start = futureStart();
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());
        long reservationId = jdbc.queryForObject(
                "select id from reservation where vehicle_id = ?", Long.class, fixture.vehicleId());

        mockMvc.perform(get("/reservations/{id}", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationId))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.vehicleId").value(fixture.vehicleId()))
                .andExpect(jsonPath("$.userId").value(fixture.userId()))
                .andExpect(jsonPath("$.teamId").value(fixture.teamId()))
                .andExpect(jsonPath("$.vehicleCode").value(fixture.vehicleSerial()))
                .andExpect(jsonPath("$.startAt").value(start.toString()))
                .andExpect(jsonPath("$.endAt").value(start.plus(Duration.ofHours(1)).toString()))
                .andExpect(jsonPath("$.pickupDeadline").value(start.plusSeconds(900).toString()))
                .andExpect(jsonPath("$.maxDurationMinutesSnapshot").value(120))
                .andExpect(jsonPath("$.minBatteryPercentSnapshot").value(25))
                .andExpect(jsonPath("$.pickupWindowMinutesSnapshot").value(15))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        mockMvc.perform(get("/reservations/{id}", reservationId)
                        .session(session(fixture.municipalityId(), 999_999L, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationId))
                .andExpect(jsonPath("$.userId").value(fixture.userId()));
    }

    @Test
    @DisplayName("Refuses another field worker in the same municipality viewing a reservation")
    void refusesAnotherWorkersReservation() throws Exception {
        Fixture fixture = fixture("details-other-worker");
        Instant start = futureStart();
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());
        long reservationId = jdbc.queryForObject(
                "select id from reservation where vehicle_id = ?", Long.class, fixture.vehicleId());
        long otherWorkerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, 'Other Worker', ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, fixture.municipalityId(), fixture.teamId(), "other-" + UUID.randomUUID());

        mockMvc.perform(get("/reservations/{id}", reservationId)
                        .session(session(fixture.municipalityId(), otherWorkerId, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects unauthorized roles and unauthenticated callers viewing reservation details")
    void rejectsUnauthorizedRolesOnGetById() throws Exception {
        Fixture fixture = fixture("details-auth");
        Instant start = futureStart();
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());
        long reservationId = jdbc.queryForObject(
                "select id from reservation where vehicle_id = ?", Long.class, fixture.vehicleId());

        mockMvc.perform(get("/reservations/{id}", reservationId)
                        .session(session(fixture.municipalityId(), fixture.userId(), AppUserRole.MUNICIPAL_ADMINISTRATOR)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/reservations/{id}", reservationId)
                        .session(session(fixture.municipalityId(), fixture.userId(), AppUserRole.FIELD_TECHNICIAN)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/reservations/{id}", reservationId))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Returns 404 for missing or foreign-municipality reservations")
    void returnsNotFoundForMissingOrForeignReservation() throws Exception {
        Fixture fixtureA = fixture("details-muni-a");
        Fixture fixtureB = fixture("details-muni-b");
        Instant start = futureStart();
        mockMvc.perform(post("/reservations")
                        .session(session(fixtureB, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixtureB.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());
        long foreignReservationId = jdbc.queryForObject(
                "select id from reservation where vehicle_id = ?", Long.class, fixtureB.vehicleId());

        mockMvc.perform(get("/reservations/{id}", 999_999L)
                        .session(session(fixtureA, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/reservations/{id}", foreignReservationId)
                        .session(session(fixtureA, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/reservations/{id}", foreignReservationId)
                        .session(session(fixtureA, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Rejects scheduled reservation when startAt is in the past")
    void rejectsScheduledReservationInThePast() throws Exception {
        Fixture fixture = fixture("past-start");
        Instant pastStart = Instant.now().minus(Duration.ofMinutes(10))
                .truncatedTo(java.time.temporal.ChronoUnit.SECONDS);

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), pastStart, pastStart.plus(Duration.ofHours(1)))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Reservation startAt cannot be in the past"));
    }

    @Test
    @DisplayName("Rejects out-of-service vehicles on scheduled and immediate reservations")
    @Requirement("MT-37")
    void rejectsOutOfServiceVehicles() throws Exception {
        Fixture fixture = fixture("out-of-service");
        jdbc.update("update vehicle set status = 'OUT_OF_SERVICE' where id = ?", fixture.vehicleId());
        Instant start = futureStart();

        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), start, start.plus(Duration.ofHours(1)))))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Vehicle status rule violated: vehicle is out of service"));

        mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(immediateRequest(fixture.vehicleId(), 30)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason")
                        .value("Vehicle status rule violated: vehicle is out of service"));
    }

    @Test
    @DisplayName("Lists reservations with A/B isolation, operator municipality scope, status and period filters")
    void listsReservationsByScopeStatusAndPeriod() throws Exception {
        Fixture fixture = fixture("list-mine");
        Instant earlierStart = futureStart();
        Instant laterStart = earlierStart.plus(Duration.ofHours(3));
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), earlierStart, earlierStart.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(fixture.vehicleId(), laterStart, laterStart.plus(Duration.ofHours(1)))))
                .andExpect(status().isCreated());
        jdbc.update("""
                update reservation set status = 'CANCELLED'
                where vehicle_id = ? and start_at = ?
                """, fixture.vehicleId(), OffsetDateTime.ofInstant(earlierStart, ZoneOffset.UTC));

        long otherWorkerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, 'Other Worker', ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, fixture.municipalityId(), fixture.teamId(), "list-other-" + UUID.randomUUID());
        Instant otherStart = laterStart.plus(Duration.ofHours(2));
        jdbc.update("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 120, 25, 15)
                """, fixture.municipalityId(), fixture.vehicleId(), otherWorkerId, fixture.teamId(),
                OffsetDateTime.ofInstant(otherStart, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(otherStart.plus(Duration.ofHours(1)), ZoneOffset.UTC));

        Fixture foreign = fixture("list-foreign");
        Instant foreignStart = futureStart();
        long foreignReservationId = insertReservation(
                foreign, "CONFIRMED", foreignStart, foreignStart.plus(Duration.ofHours(1)));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].startAt").value(laterStart.toString()))
                .andExpect(jsonPath("$.content[1].startAt").value(earlierStart.toString()));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture.municipalityId(), otherWorkerId, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].startAt").value(otherStart.toString()))
                .andExpect(jsonPath("$.content[0].userId").value(otherWorkerId));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.content[0].startAt").value(otherStart.toString()))
                .andExpect(jsonPath("$.content[1].startAt").value(laterStart.toString()))
                .andExpect(jsonPath("$.content[2].startAt").value(earlierStart.toString()));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FLEET_OPERATOR))
                        .param("status", "CONFIRMED")
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].startAt").value(otherStart.toString()))
                .andExpect(jsonPath("$.content[1].startAt").value(laterStart.toString()));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .param("status", "CONFIRMED")
                        .param("page", "0")
                        .param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .param("from", earlierStart.toString())
                        .param("to", laterStart.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].startAt").value(earlierStart.toString()))
                .andExpect(jsonPath("$.content[0].status").value("CANCELLED"));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .param("from", earlierStart.plus(Duration.ofMinutes(30)).toString())
                        .param("to", earlierStart.plus(Duration.ofMinutes(40)).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].startAt").value(earlierStart.toString()));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .param("from", laterStart.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].startAt").value(laterStart.toString()));

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .param("from", laterStart.toString())
                        .param("to", earlierStart.toString()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/reservations")
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .param("page", "-1"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/reservations")
                        .session(session(foreign.municipalityId(), foreign.userId(), AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(foreignReservationId));
    }

    @Test
    @DisplayName("Cancels a confirmed reservation and records the status history event")
    @Requirement("MT-38")
    void cancelsConfirmedReservationAndRecordsHistory() throws Exception {
        Fixture fixture = fixture("cancel-ok");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "CONFIRMED", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", fixture.vehicleId());

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(reservationId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals("CANCELLED", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'CANCELLED' and occurred_at is not null
                """, Integer.class, reservationId));
        assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Keeps a vehicle blocked by maintenance after a reservation is cancelled")
    @Requirement("MT-38")
    void keepsVehicleBlockedByMaintenanceOnCancellation() throws Exception {
        Fixture fixture = fixture("cancel-maintenance");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "CONFIRMED", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));
        jdbc.update("update vehicle set status = 'MAINTENANCE' where id = ?", fixture.vehicleId());

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals("MAINTENANCE", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Rejects cancelling a reservation whose trip is already active")
    @Requirement("MT-38")
    void rejectsCancellationWhenTripIsActive() throws Exception {
        Fixture fixture = fixture("cancel-trip-active");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "IN_PROGRESS", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));
        jdbc.update("update vehicle set status = 'IN_USE' where id = ?", fixture.vehicleId());

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Reservation cannot be cancelled after the trip has started"));

        assertEquals("IN_PROGRESS", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from reservation_event where reservation_id = ?",
                Integer.class, reservationId));
    }

    @Test
    @DisplayName("Rejects cancelling an already finished reservation")
    void rejectsCancellingFinishedReservation() throws Exception {
        Fixture fixture = fixture("cancel-finished");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "COMPLETED", now.minus(Duration.ofHours(2)), now.minus(Duration.ofHours(1)));

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Reservation is not cancellable in status COMPLETED"));

        assertEquals("COMPLETED", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
    }

    @Test
    @DisplayName("Returns forbidden when another field worker tries to cancel the reservation")
    void returnsForbiddenWhenAnotherFieldWorkerCancels() throws Exception {
        Fixture fixture = fixture("cancel-other-worker");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "CONFIRMED", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));
        long otherUserId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, 'Other Worker', ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, fixture.municipalityId(), fixture.teamId(), "cancel-other-" + UUID.randomUUID());

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture.municipalityId(), otherUserId, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isForbidden());

        assertEquals("CONFIRMED", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId));
    }

    @Test
    @DisplayName("Returns forbidden when a fleet operator tries to cancel a reservation")
    void returnsForbiddenWhenFleetOperatorCancels() throws Exception {
        Fixture fixture = fixture("cancel-fleet-operator");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "CONFIRMED", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Returns not found for missing and foreign reservations")
    void returnsNotFoundWhenCancellingMissingOrForeignReservation() throws Exception {
        Fixture fixtureA = fixture("cancel-not-found-a");
        Fixture fixtureB = fixture("cancel-not-found-b");
        Instant now = Instant.now();
        long foreignReservationId = insertReservation(
                fixtureB, "CONFIRMED", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));

        mockMvc.perform(post("/reservations/{id}/cancel", 999_999L)
                        .session(session(fixtureA, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/reservations/{id}/cancel", foreignReservationId)
                        .session(session(fixtureA, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Returns the reservation history after cancellation with its final status and timestamps")
    @Requirement("MT-38")
    void returnsHistoryAfterCancellation() throws Exception {
        Fixture fixture = fixture("history-cancel");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "CONFIRMED", now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));
        Instant confirmedAt = Instant.parse("2026-01-01T08:00:00Z");
        insertEvent(reservationId, "CONFIRMED", confirmedAt);
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", fixture.vehicleId());

        mockMvc.perform(post("/reservations/{id}/cancel", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/reservations/{id}/history", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].occurredAt").value(confirmedAt.toString()))
                .andExpect(jsonPath("$.content[1].status").value("CANCELLED"))
                .andExpect(jsonPath("$.content[1].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/reservations/{id}/history", reservationId)
                        .session(session(fixture, AppUserRole.FLEET_OPERATOR)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[1].status").value("CANCELLED"));
    }

    @Test
    @DisplayName("Returns the reservation history after expiry with its final status and timestamps")
    @Requirement("MT-38")
    void returnsHistoryAfterExpiry() throws Exception {
        Fixture fixture = fixture("history-expiry");
        Instant now = Instant.now();
        long reservationId = insertReservation(
                fixture, "CONFIRMED", now.minus(Duration.ofMinutes(20)), now.plus(Duration.ofMinutes(40)));
        Instant confirmedAt = Instant.parse("2026-01-01T08:00:00Z");
        insertEvent(reservationId, "CONFIRMED", confirmedAt);
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", fixture.vehicleId());

        lifecycleScheduler.synchronize(now);

        mockMvc.perform(get("/reservations/{id}/history", reservationId)
                        .session(session(fixture, AppUserRole.FIELD_WORKER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].status").value("CONFIRMED"))
                .andExpect(jsonPath("$.content[0].occurredAt").value(confirmedAt.toString()))
                .andExpect(jsonPath("$.content[1].status").value("EXPIRED"))
                .andExpect(jsonPath("$.content[1].occurredAt").isNotEmpty())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    private long insertReservation(Fixture fixture, String status, Instant start, Instant end) {
        return jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, ?, ?, ?, 120, 25, 15) returning id
                """, Long.class, fixture.municipalityId(), fixture.vehicleId(), fixture.userId(),
                fixture.teamId(), OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(end, ZoneOffset.UTC), status);
    }

    private void insertEvent(long reservationId, String status, Instant occurredAt) {
        jdbc.update("""
                insert into reservation_event (reservation_id, status, occurred_at)
                values (?, ?, ?)
                """, reservationId, status, OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
    }

    private void assertOneCreatedAndOneConflict(Fixture fixture, String path, String body) throws Exception {
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch begin = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<Integer> first = executor.submit(() -> postInParallel(fixture, path, body, ready, begin));
            Future<Integer> second = executor.submit(() -> postInParallel(fixture, path, body, ready, begin));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            begin.countDown();
            int firstStatus = first.get(10, TimeUnit.SECONDS);
            int secondStatus = second.get(10, TimeUnit.SECONDS);

            assertEquals(1, (firstStatus == 201 ? 1 : 0) + (secondStatus == 201 ? 1 : 0));
            assertEquals(1, (firstStatus == 409 ? 1 : 0) + (secondStatus == 409 ? 1 : 0));
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, fixture.vehicleId()));
    }

    private int postInParallel(
            Fixture fixture, String path, String body, CountDownLatch ready, CountDownLatch begin)
            throws Exception {
        ready.countDown();
        if (!begin.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent reservation requests did not start");
        }
        MvcResult result = mockMvc.perform(post(path)
                        .session(session(fixture, AppUserRole.FIELD_WORKER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        return result.getResponse().getStatus();
    }

    private Fixture fixture(String prefix) {
        return fixture(prefix, true);
    }

    private Fixture fixture(String prefix, boolean includeBatteryReading) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id", Long.class,
                municipalityId, suffix);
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
        long userId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        Fixture fixture = new Fixture(municipalityId, teamId, vehicleId, userId, suffix, suffix);
        if (includeBatteryReading) {
            sendBatteryLevel(fixture, 80.0, Instant.now());
        }
        return fixture;
    }

    private void sendBatteryLevel(Fixture fixture, double level, Instant timestamp) {
        String payload = """
                {"schema_version":1,"event_type":"battery","timestamp":"%s",
                 "vehicle_id":"%s","municipality":"%s","data":{"battery_level":%s}}
                """.formatted(timestamp, fixture.vehicleSerial(), fixture.municipalityName(), level);
        var event = telemetryMessageParser.parse(
                "telemetry/" + fixture.municipalityName() + "/" + fixture.vehicleSerial(),
                payload.getBytes(java.nio.charset.StandardCharsets.UTF_8),
                Instant.now());
        assertTrue(event.isPresent());
        batteryTelemetryStore.update(
                event.get().municipality(),
                event.get().vehicleSerial(),
                (Double) event.get().payload().get("battery_level"),
                event.get().eventTime());
    }

    private MockHttpSession session(Fixture fixture, AppUserRole role) {
        return session(fixture.municipalityId(), fixture.userId(), role);
    }

    private MockHttpSession session(long municipalityId, long userId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        return session;
    }

    private Instant futureStart() {
        return Instant.now().plus(Duration.ofHours(2)).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    }

    private String request(long vehicleId, Instant startAt, Instant endAt) {
        return """
                {"vehicleId":%d,"startAt":"%s","endAt":"%s"}
                """.formatted(vehicleId, startAt, endAt);
    }

    private String immediateRequest(long vehicleId, int durationMinutes) {
        return """
                {"vehicleId":%d,"durationMinutes":%d}
                """.formatted(vehicleId, durationMinutes);
    }

    private String vehicleStatus(long vehicleId) {
        return jdbc.queryForObject("select status from vehicle where id = ?", String.class, vehicleId);
    }

    private record Fixture(
            long municipalityId, long teamId, long vehicleId, long userId, String vehicleSerial,
            String municipalityName) {
    }
}
