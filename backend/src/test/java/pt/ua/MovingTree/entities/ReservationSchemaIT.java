package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Reservation schema integration tests")
class ReservationSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates the reservation schema and overlap constraint")
    void migrationCreatesReservationSchemaAndOverlapConstraint() {
        assertTrue(jdbc.queryForObject(
                "select exists (select 1 from pg_extension where extname = 'btree_gist')", Boolean.class));
        assertEquals(Set.of(
                        "id", "municipality_id", "vehicle_id", "user_id", "team_id", "start_at", "end_at",
                        "status", "max_duration_minutes_snapshot", "min_battery_percent_snapshot",
                        "pickup_window_minutes_snapshot", "created_at"),
                jdbc.queryForList("""
                        select column_name from information_schema.columns
                        where table_schema = current_schema() and table_name = 'reservation'
                        """, String.class).stream().collect(Collectors.toSet()));
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from pg_constraint
                    where conname = 'ex_reservation_vehicle_period'
                      and contype = 'x'
                )
                """, Boolean.class));
    }

    @Test
    @DisplayName("Database rejects overlapping reservation inserts")
    @Requirement("MT-37")
    void rejectsOverlappingInsert() {
        Fixture fixture = fixture("overlap");
        Instant start = Instant.parse("2030-01-01T10:00:00Z");
        insertReservation(fixture, start, start.plusSeconds(3_600));

        assertThrows(DataIntegrityViolationException.class,
                () -> insertReservation(fixture, start.plusSeconds(1_800), start.plusSeconds(5_400)));
    }

    @Test
    @DisplayName("Database allows adjacent reservation intervals")
    void allowsAdjacentIntervals() {
        Fixture fixture = fixture("adjacent");
        Instant start = Instant.parse("2030-01-01T10:00:00Z");
        insertReservation(fixture, start, start.plusSeconds(3_600));
        insertReservation(fixture, start.plusSeconds(3_600), start.plusSeconds(7_200));

        assertEquals(2, reservationCount(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Concurrent overlapping inserts leave exactly one reservation row")
    @Requirement("MT-37")
    void concurrentOverlappingInsertsLeaveOneRow() throws Exception {
        Fixture fixture = fixture("concurrent");
        Instant start = Instant.parse("2030-01-01T10:00:00Z");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch begin = new CountDownLatch(1);
        AtomicInteger inserted = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);

        try {
            Future<?> first = executor.submit(() -> tryInsert(fixture, start, ready, begin, inserted));
            Future<?> second = executor.submit(() -> tryInsert(fixture, start, ready, begin, inserted));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            begin.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1, inserted.get());
        assertEquals(1, reservationCount(fixture.vehicleId()));
    }

    private void tryInsert(
            Fixture fixture,
            Instant start,
            CountDownLatch ready,
            CountDownLatch begin,
            AtomicInteger inserted) {
        ready.countDown();
        try {
            if (!begin.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent insert did not start");
            }
            insertReservation(fixture, start, start.plusSeconds(3_600));
            inserted.incrementAndGet();
        } catch (DataIntegrityViolationException expected) {
            // The exclusion constraint rejects the losing insert.
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(exception);
        }
    }

    private Fixture fixture(String prefix) {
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
        return new Fixture(municipalityId, vehicleId, userId, teamId);
    }

    private void insertReservation(Fixture fixture, Instant start, Instant end) {
        jdbc.update("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot, pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 120, 25, 15)
                """, fixture.municipalityId(), fixture.vehicleId(), fixture.userId(), fixture.teamId(),
                OffsetDateTime.ofInstant(start, ZoneOffset.UTC), OffsetDateTime.ofInstant(end, ZoneOffset.UTC));
    }

    private int reservationCount(long vehicleId) {
        return jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, vehicleId);
    }

    private record Fixture(long municipalityId, long vehicleId, long userId, long teamId) {
    }
}
