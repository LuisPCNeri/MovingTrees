package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DisplayName("Vehicle availability controller integration tests")
class VehicleAvailabilityControllerIT extends PostgresIntegrationTest {
    private static final Instant FROM = Instant.parse("2030-01-01T09:00:00Z");
    private static final Instant TO = Instant.parse("2030-01-01T17:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Returns sorted, clipped, and merged booked intervals for active reservations in range")
    @Requirement("MT-37")
    void returnsSortedAndMergedBookedIntervalsForRange() throws Exception {
        Fixture fixture = fixture("availability-merged");
        insertReservation(fixture, at("14:00"), at("15:00"), "CONFIRMED");
        insertReservation(fixture, at("10:00"), at("11:00"), "CONFIRMED");
        insertReservation(fixture, at("11:00"), at("12:00"), "IN_PROGRESS");
        insertReservation(fixture, at("08:00"), at("09:30"), "CONFIRMED");
        insertReservation(fixture, at("16:30"), at("18:00"), "IN_PROGRESS");
        insertReservation(fixture, at("06:00"), at("08:00"), "CONFIRMED");
        insertReservation(fixture, at("18:00"), at("19:00"), "CONFIRMED");

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(session(fixture.municipalityId(), fixture.userId(), AppUserRole.FIELD_WORKER))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicleId").value(fixture.vehicleId()))
                .andExpect(jsonPath("$.from").value(FROM.toString()))
                .andExpect(jsonPath("$.to").value(TO.toString()))
                .andExpect(jsonPath("$.bookedIntervals.length()").value(4))
                .andExpect(jsonPath("$.bookedIntervals[0].startAt").value(at("09:00").toString()))
                .andExpect(jsonPath("$.bookedIntervals[0].endAt").value(at("09:30").toString()))
                .andExpect(jsonPath("$.bookedIntervals[1].startAt").value(at("10:00").toString()))
                .andExpect(jsonPath("$.bookedIntervals[1].endAt").value(at("12:00").toString()))
                .andExpect(jsonPath("$.bookedIntervals[2].startAt").value(at("14:00").toString()))
                .andExpect(jsonPath("$.bookedIntervals[2].endAt").value(at("15:00").toString()))
                .andExpect(jsonPath("$.bookedIntervals[3].startAt").value(at("16:30").toString()))
                .andExpect(jsonPath("$.bookedIntervals[3].endAt").value(at("17:00").toString()));
    }

    @Test
    @DisplayName("Excludes cancelled, expired, and completed reservations from booked intervals")
    @Requirement("MT-37")
    void excludesCancelledExpiredAndCompletedReservations() throws Exception {
        Fixture fixture = fixture("availability-excluded");
        insertReservation(fixture, at("09:30"), at("10:30"), "CANCELLED");
        insertReservation(fixture, at("11:00"), at("12:00"), "EXPIRED");
        insertReservation(fixture, at("12:30"), at("13:30"), "COMPLETED");
        insertReservation(fixture, at("14:00"), at("15:00"), "CONFIRMED");
        // Adjacent active reservations ending at from or starting at to must not overlap [from, to)
        insertReservation(fixture, at("07:00"), at("09:00"), "CONFIRMED");
        insertReservation(fixture, at("17:00"), at("18:00"), "CONFIRMED");

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(session(fixture.municipalityId(), fixture.userId(), AppUserRole.FIELD_WORKER))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedIntervals.length()").value(1))
                .andExpect(jsonPath("$.bookedIntervals[0].startAt").value(at("14:00").toString()))
                .andExpect(jsonPath("$.bookedIntervals[0].endAt").value(at("15:00").toString()));

        Fixture cancelledOnly = fixture("availability-cancelled-only");
        insertReservation(cancelledOnly, at("10:00"), at("11:00"), "CANCELLED");

        mockMvc.perform(get("/vehicles/{id}/availability", cancelledOnly.vehicleId())
                        .session(session(
                                cancelledOnly.municipalityId(), cancelledOnly.userId(), AppUserRole.FIELD_WORKER))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookedIntervals.length()").value(0));
    }

    @Test
    @DisplayName("Rejects invalid, missing, and malformed date ranges with 400")
    void rejectsInvalidMissingAndMalformedRanges() throws Exception {
        Fixture fixture = fixture("availability-bad-request");
        MockHttpSession fieldWorker = session(
                fixture.municipalityId(), fixture.userId(), AppUserRole.FIELD_WORKER);

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(fieldWorker)
                        .param("from", FROM.toString())
                        .param("to", FROM.toString()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(fieldWorker)
                        .param("from", TO.toString())
                        .param("to", FROM.toString()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(fieldWorker)
                        .param("from", FROM.toString()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(fieldWorker)
                        .param("from", "invalid-instant")
                        .param("to", TO.toString()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/vehicles/{id}/availability", "not-a-number")
                        .session(fieldWorker)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Rejects non-field-worker and unauthenticated callers with 403")
    void rejectsUnauthorizedCallers() throws Exception {
        Fixture fixture = fixture("availability-auth");

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(session(fixture.municipalityId(), fixture.userId(), AppUserRole.FLEET_OPERATOR))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .session(session(
                                fixture.municipalityId(), fixture.userId(), AppUserRole.MUNICIPAL_ADMINISTRATOR))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/vehicles/{id}/availability", fixture.vehicleId())
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Returns 404 for missing, foreign-municipality, or soft-deleted vehicles")
    void returnsNotFoundForMissingForeignAndDeletedVehicles() throws Exception {
        Fixture fixtureA = fixture("availability-muni-a");
        Fixture fixtureB = fixture("availability-muni-b");
        MockHttpSession sessionA = session(
                fixtureA.municipalityId(), fixtureA.userId(), AppUserRole.FIELD_WORKER);

        mockMvc.perform(get("/vehicles/{id}/availability", 999_999L)
                        .session(sessionA)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/vehicles/{id}/availability", fixtureB.vehicleId())
                        .session(sessionA)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isNotFound());

        jdbc.update("update vehicle set deleted = true where id = ?", fixtureA.vehicleId());

        mockMvc.perform(get("/vehicles/{id}/availability", fixtureA.vehicleId())
                        .session(sessionA)
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isNotFound());
    }

    private Fixture fixture(String prefix) {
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
        return new Fixture(municipalityId, teamId, vehicleId, userId);
    }

    private void insertReservation(Fixture fixture, Instant startAt, Instant endAt, String status) {
        jdbc.update("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, ?, ?, ?, 120, 25, 15)
                """, fixture.municipalityId(), fixture.vehicleId(), fixture.userId(), fixture.teamId(),
                OffsetDateTime.ofInstant(startAt, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(endAt, ZoneOffset.UTC),
                status);
    }

    private MockHttpSession session(long municipalityId, long userId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        return session;
    }

    private static Instant at(String hourMinute) {
        return Instant.parse("2030-01-01T" + hourMinute + ":00Z");
    }

    private record Fixture(long municipalityId, long teamId, long vehicleId, long userId) {
    }
}
