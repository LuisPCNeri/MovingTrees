package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Trips controller integration tests")
class TripsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Starting a valid reservation creates a trip and puts its vehicle in use")
    @Requirement("MT-39")
    void startsReservationAsTripAndMarksVehicleInUse() throws Exception {
        Fixture fixture = fixture();
        long vehicleId = fixture.firstVehicleId();
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", vehicleId);
        Instant now = Instant.now();
        long reservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot, pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 120, 25, 15) returning id
                """, Long.class, fixture.municipalityId(), vehicleId, fixture.callerId(), fixture.teamId(),
                java.sql.Timestamp.from(now.minusSeconds(60)), java.sql.Timestamp.from(now.plusSeconds(3600)));

        mockMvc.perform(post("/trips").session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.originHubId").value(fixture.firstHubId()));

        assertEquals("IN_USE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, vehicleId));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from trip where reservation_id = ?", Integer.class, reservationId));
    }

    @Test
    @DisplayName("Rejects viewing another worker's trip")
    @Requirement("MT-39")
    void deniesTripDetailsToAnotherWorker() throws Exception {
        Fixture fixture = fixture();
        long tripId = trip(fixture, fixture.otherUserId(), fixture.secondVehicleId(),
                "COMPLETED", "2030-01-05T10:00:00Z");

        mockMvc.perform(get("/trips/{id}", tripId).session(session(fixture)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Ending a trip moves the vehicle to its destination and recalculates hub alerts")
    @Requirement("MT-39")
    void endingTripMovesVehicleAndRecalculatesOccupancy() throws Exception {
        Fixture fixture = fixture();
        long vehicleId = fixture.firstVehicleId();
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", vehicleId);
        jdbc.update("update hub set min_occupancy = 1 where id = ?", fixture.firstHubId());
        jdbc.update("update hub set max_occupancy = 0 where id = ?", fixture.secondHubId());
        Instant now = Instant.now();
        long reservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot, pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 120, 25, 15) returning id
                """, Long.class, fixture.municipalityId(), vehicleId, fixture.callerId(), fixture.teamId(),
                java.sql.Timestamp.from(now.minusSeconds(60)), java.sql.Timestamp.from(now.plusSeconds(3600)));
        MockHttpSession session = session(fixture);
        var started = mockMvc.perform(post("/trips").session(session)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        long tripId = objectMapper.readTree(started.getResponse().getContentAsString()).path("id").asLong();

        mockMvc.perform(post("/trips/{id}/end", tripId).session(session)
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.secondHubId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAST"))
                .andExpect(jsonPath("$.endHubId").value(fixture.secondHubId()));

        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, vehicleId));
        assertEquals(fixture.secondHubId(), jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, vehicleId));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from occupancy_alert where cleared_at is null
                  and hub_id in (?, ?)
                """, Integer.class, fixture.firstHubId(), fixture.secondHubId()));
    }

    @Test
    @DisplayName("Returns only the caller's trips with status, hub, period, and page filters")
    void listsOnlyCallersTripsAndAppliesFilters() throws Exception {
        Fixture fixture = fixture();
        long activeTripId = trip(fixture, fixture.callerId(), fixture.firstVehicleId(),
                "IN_PROGRESS", "2030-01-08T10:00:00Z");
        long pastTripId = trip(fixture, fixture.callerId(), fixture.secondVehicleId(),
                "COMPLETED", "2030-01-05T10:00:00Z");
        trip(fixture, fixture.otherUserId(), fixture.secondVehicleId(), "COMPLETED", "2030-01-06T10:00:00Z");

        MockHttpSession session = session(fixture);
        mockMvc.perform(get("/trips").session(session).param("page", "0").param("size", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(activeTripId))
                .andExpect(jsonPath("$.content[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/trips").session(session)
                        .param("status", "PAST")
                        .param("from", "2030-01-01T00:00:00Z")
                        .param("to", "2030-01-07T00:00:00Z")
                        .param("hubId", Long.toString(fixture.secondHubId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(pastTripId))
                .andExpect(jsonPath("$.content[0].status").value("PAST"))
                .andExpect(jsonPath("$.content[0].hubId").value(fixture.secondHubId()))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("Excludes trips ending exactly at the exclusive from bound")
    void excludesTripEndingAtFromBound() throws Exception {
        Fixture fixture = fixture();
        trip(fixture, fixture.callerId(), fixture.firstVehicleId(),
                "COMPLETED", "2030-01-05T10:00:00Z");

        mockMvc.perform(get("/trips").session(session(fixture))
                        .param("status", "PAST")
                        .param("from", "2030-01-05T11:00:00Z")
                        .param("to", "2030-01-06T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Includes an active trip that started before the from bound")
    void includesActiveTripOverlappingFromBound() throws Exception {
        Fixture fixture = fixture();
        long activeTripId = trip(fixture, fixture.callerId(), fixture.firstVehicleId(),
                "IN_PROGRESS", "2030-01-05T10:00:00Z");

        mockMvc.perform(get("/trips").session(session(fixture))
                        .param("status", "ACTIVE")
                        .param("from", "2030-01-05T10:30:00Z")
                        .param("to", "2030-01-06T00:00:00Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(activeTripId))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    @DisplayName("Trip charge endpoint returns the amounts recorded in the charge view")
    void returnsChargesMatchingLedger() throws Exception {
        Fixture fixture = fixture();
        long tripId = trip(fixture, fixture.callerId(), fixture.firstVehicleId(),
                "COMPLETED", "2030-01-05T10:00:00Z");
        jdbc.update("""
                update reservation set deposit_charge = ?, overtime_charge = ?
                where id = (select reservation_id from trip where id = ?)
                """, new java.math.BigDecimal("12.50"), new java.math.BigDecimal("3.25"), tripId);
        Long reservationId = jdbc.queryForObject(
                "select reservation_id from trip where id = ?", Long.class, tripId);
        var ledgerAmounts = jdbc.queryForMap("""
                select deposit_charge, overtime_charge, total_charge
                from trip_charge_summary where trip_id = ?
                """, reservationId);

        mockMvc.perform(get("/trips/{id}/charges", tripId).session(session(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tripId").value(tripId))
                .andExpect(jsonPath("$.deposit").value(((Number) ledgerAmounts.get("deposit_charge")).doubleValue()))
                .andExpect(jsonPath("$.overtime").value(((Number) ledgerAmounts.get("overtime_charge")).doubleValue()))
                .andExpect(jsonPath("$.total").value(((Number) ledgerAmounts.get("total_charge")).doubleValue()));

        assertEquals(new java.math.BigDecimal("15.75"), ledgerAmounts.get("total_charge"));
    }

    @Test
    @DisplayName("Trip without recorded charges has a zero charge summary")
    void returnsZeroChargesForTripWithoutCharges() throws Exception {
        Fixture fixture = fixture();
        long tripId = trip(fixture, fixture.callerId(), fixture.firstVehicleId(),
                "COMPLETED", "2030-01-05T10:00:00Z");

        mockMvc.perform(get("/trips/{id}/charges", tripId).session(session(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deposit").value(0))
                .andExpect(jsonPath("$.overtime").value(0))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    @DisplayName("Trip charge lookup returns 403 for another worker's trip")
    void rejectsAnotherWorkersTripCharges() throws Exception {
        Fixture fixture = fixture();
        long tripId = trip(fixture, fixture.otherUserId(), fixture.secondVehicleId(),
                "COMPLETED", "2030-01-05T10:00:00Z");

        mockMvc.perform(get("/trips/{id}/charges", tripId).session(session(fixture)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Trip charge lookup returns 404 for an unknown trip")
    void returnsNotFoundForUnknownTripCharges() throws Exception {
        Fixture fixture = fixture();

        mockMvc.perform(get("/trips/{id}/charges", Long.MAX_VALUE).session(session(fixture)))
                .andExpect(status().isNotFound());
    }

    private Fixture fixture() {
        String suffix = "trip-list-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id", Long.class,
                municipalityId, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, suffix, municipalityId);
        long callerId = user(municipalityId, teamId, suffix + "-caller");
        long otherUserId = user(municipalityId, teamId, suffix + "-other");
        long firstHubId = hub(municipalityId, suffix + "-hub-a");
        long secondHubId = hub(municipalityId, suffix + "-hub-b");
        long firstVehicleId = vehicle(municipalityId, typeId, firstHubId, suffix + "-vehicle-a");
        long secondVehicleId = vehicle(municipalityId, typeId, secondHubId, suffix + "-vehicle-b");
        return new Fixture(municipalityId, teamId, callerId, otherUserId,
                firstHubId, secondHubId, firstVehicleId, secondVehicleId);
    }

    private long user(long municipalityId, long teamId, String username) {
        return jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username);
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long vehicle(long municipalityId, long typeId, long hubId, String serial) {
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
    }

    private long trip(Fixture fixture, long userId, long vehicleId, String status, String startAt) {
        Instant start = Instant.parse(startAt);
        long reservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, ?, 120, 25, 15) returning id
                """, Long.class,
                fixture.municipalityId(), vehicleId, userId, fixture.teamId(),
                OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(start.plusSeconds(3_600), ZoneOffset.UTC), status);
        Long hubId = jdbc.queryForObject("select hub_id from vehicle where id = ?", Long.class, vehicleId);
        boolean past = status.equals("COMPLETED");
        return jdbc.queryForObject("""
                insert into trip (
                    municipality_id, reservation_id, vehicle_id, user_id, origin_hub_id, end_hub_id,
                    started_at, ended_at, distance_km, status
                ) values (?, ?, ?, ?, ?, ?, ?, ?, 0, ?)
                returning id
                """, Long.class, fixture.municipalityId(), reservationId, vehicleId, userId, hubId,
                past ? hubId : null, OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                past ? OffsetDateTime.ofInstant(start.plusSeconds(3_600), ZoneOffset.UTC) : null,
                past ? "PAST" : "ACTIVE");
    }

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, "FIELD_WORKER");
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.callerId());
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, fixture.teamId());
        return session;
    }

    private record Fixture(long municipalityId, long teamId, long callerId, long otherUserId,
            long firstHubId, long secondHubId, long firstVehicleId, long secondVehicleId) {
    }
}
