package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.ReservationResponse;
import pt.ua.MovingTree.enums.ReservationStatus;
import pt.ua.MovingTree.exceptions.ReservationNotCancellableException;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
@DisplayName("Reservation cancellation integration tests")
class ReservationCancellationIT extends PostgresIntegrationTest {
    @Autowired
    private ReservationService reservationService;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;
    @MockitoBean
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Cancellation writes a history event and releases the vehicle")
    void cancellationWritesHistoryEventAndReleasesVehicle() {
        Instant now = Instant.now();
        Fixture fixture = fixture("cancel-it-history", "CONFIRMED", now.minus(Duration.ofMinutes(5)),
                now.plus(Duration.ofMinutes(55)));
        Instant confirmedAt = now.minus(Duration.ofMinutes(10));
        insertEvent(fixture.reservationId(), "CONFIRMED", confirmedAt);
        jdbc.update("update vehicle set status = 'RESERVED' where id = ?", fixture.vehicleId());
        when(callerGuard.requireFieldWorker()).thenReturn(fixture.municipalityId());
        when(callerGuard.requireCallerUserId()).thenReturn(fixture.userId());

        ReservationResponse response = reservationService.cancel(fixture.reservationId());
        entityManager.flush();

        assertEquals(ReservationStatus.CANCELLED, response.status());
        assertEquals("CANCELLED", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, fixture.reservationId()));
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertEquals(List.of("CONFIRMED", "CANCELLED"), jdbc.queryForList("""
                select status from reservation_event
                where reservation_id = ? order by occurred_at, id
                """, String.class, fixture.reservationId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from reservation_event
                where reservation_id = ? and status = 'CANCELLED' and occurred_at >= ?::timestamptz
                """, Integer.class, fixture.reservationId(),
                OffsetDateTime.ofInstant(confirmedAt, ZoneOffset.UTC)));
    }

    @Test
    @DisplayName("Rejects cancellation while a trip is active without writing history")
    void rejectsCancellationWhileTripIsActive() {
        Instant now = Instant.now();
        Fixture fixture = fixture("cancel-it-active-trip", "IN_PROGRESS", now.minus(Duration.ofMinutes(5)),
                now.plus(Duration.ofMinutes(55)));
        jdbc.update("update vehicle set status = 'IN_USE' where id = ?", fixture.vehicleId());
        when(callerGuard.requireFieldWorker()).thenReturn(fixture.municipalityId());
        when(callerGuard.requireCallerUserId()).thenReturn(fixture.userId());

        assertThrows(ReservationNotCancellableException.class,
                () -> reservationService.cancel(fixture.reservationId()));

        assertEquals("IN_PROGRESS", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, fixture.reservationId()));
        assertEquals("IN_USE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertTrue(jdbc.queryForList("""
                select status from reservation_event where reservation_id = ?
                """, String.class, fixture.reservationId()).isEmpty());
    }

    @Test
    @DisplayName("Cancellation keeps a vehicle blocked by maintenance")
    void cancellationKeepsVehicleBlockedByMaintenance() {
        Instant now = Instant.now();
        Fixture fixture = fixture("cancel-it-maintenance", "CONFIRMED", now.minus(Duration.ofMinutes(5)),
                now.plus(Duration.ofMinutes(55)));
        jdbc.update("update vehicle set status = 'MAINTENANCE' where id = ?", fixture.vehicleId());
        when(callerGuard.requireFieldWorker()).thenReturn(fixture.municipalityId());
        when(callerGuard.requireCallerUserId()).thenReturn(fixture.userId());

        reservationService.cancel(fixture.reservationId());
        entityManager.flush();

        assertEquals("CANCELLED", jdbc.queryForObject(
                "select status from reservation where id = ?", String.class, fixture.reservationId()));
        assertEquals("MAINTENANCE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, fixture.vehicleId()));
    }

    private Fixture fixture(String prefix, String status, Instant start, Instant end) {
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
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, suffix, typeId, hubId, municipalityId);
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
                OffsetDateTime.ofInstant(end, ZoneOffset.UTC), status);
        return new Fixture(reservationId, municipalityId, userId, vehicleId);
    }

    private void insertEvent(long reservationId, String status, Instant occurredAt) {
        jdbc.update("""
                insert into reservation_event (reservation_id, status, occurred_at)
                values (?, ?, ?)
                """, reservationId, status, OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
    }

    private record Fixture(long reservationId, long municipalityId, long userId, long vehicleId) {
    }
}
