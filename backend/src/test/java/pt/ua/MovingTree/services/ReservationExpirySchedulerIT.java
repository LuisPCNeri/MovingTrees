package pt.ua.MovingTree.services;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@TestPropertySource(properties = "reservation.scheduler.fixed-delay-ms=200")
@DisplayName("Reservation expiry scheduler integration tests")
class ReservationExpirySchedulerIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Scheduler expires an uncollected reservation after the pickup limit and releases the vehicle")
    @Requirement("MT-38")
    void schedulerExpiresUncollectedReservation() {
        Instant now = Instant.now();
        Fixture fixture = fixture(
                "expiry-scheduler", "CONFIRMED", "RESERVED",
                now.minus(Duration.ofMinutes(20)), now.plus(Duration.ofMinutes(40)));

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() -> {
            assertEquals("EXPIRED", reservationStatus(fixture.reservationId()));
            assertEquals("AVAILABLE", vehicleStatus(fixture.vehicleId()));
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from reservation_event
                    where reservation_id = ? and status = 'EXPIRED' and occurred_at is not null
                    """, Integer.class, fixture.reservationId()));
        });
    }

    @Test
    @DisplayName("Scheduler leaves a reservation within the pickup window confirmed")
    @Requirement("MT-38")
    void schedulerKeepsReservationWithinPickupWindow() {
        Instant now = Instant.now();
        Fixture fixture = fixture(
                "expiry-window", "CONFIRMED", "RESERVED",
                now.minus(Duration.ofMinutes(5)), now.plus(Duration.ofMinutes(55)));

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertEquals("CONFIRMED", reservationStatus(fixture.reservationId())));
        assertEquals("RESERVED", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Scheduler ignores a reservation whose trip has already started")
    void schedulerIgnoresStartedTrip() {
        Instant now = Instant.now();
        Fixture fixture = fixture(
                "expiry-started", "IN_PROGRESS", "IN_USE",
                now.minus(Duration.ofHours(1)), now.minus(Duration.ofMinutes(30)));

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertEquals("IN_PROGRESS", reservationStatus(fixture.reservationId())));
        assertEquals("IN_USE", vehicleStatus(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Scheduler does not expire a confirmed reservation when its vehicle is already in use")
    void schedulerDoesNotExpireConfirmedReservationWhenVehicleIsInUse() {
        Instant now = Instant.now();
        Fixture fixture = fixture(
                "expiry-confirmed-in-use", "CONFIRMED", "IN_USE",
                now.minus(Duration.ofMinutes(20)), now.plus(Duration.ofMinutes(40)));

        await().during(Duration.ofSeconds(2)).atMost(Duration.ofSeconds(3)).untilAsserted(() ->
                assertEquals("CONFIRMED", reservationStatus(fixture.reservationId())));
        assertEquals("IN_USE", vehicleStatus(fixture.vehicleId()));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'EXPIRED'
                """, Integer.class, fixture.reservationId()));
    }

    private String reservationStatus(long reservationId) {
        return jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, reservationId);
    }

    private String vehicleStatus(long vehicleId) {
        return jdbc.queryForObject("select status from vehicle where id = ?", String.class, vehicleId);
    }

    private Fixture fixture(
            String prefix, String reservationStatus, String vehicleStatus, Instant start, Instant end) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, ?) returning id
                """, Long.class, municipalityId, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix);
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, suffix, typeId, hubId, vehicleStatus, municipalityId);
        long userId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        long reservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot)
                values (?, ?, ?, ?, ?, ?, ?, 120, 25, 15) returning id
                """, Long.class, municipalityId, vehicleId, userId, teamId,
                OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(end, ZoneOffset.UTC), reservationStatus);
        return new Fixture(reservationId, vehicleId);
    }

    private record Fixture(long reservationId, long vehicleId) {
    }
}
