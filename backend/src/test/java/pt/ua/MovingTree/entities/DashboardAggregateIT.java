package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Dashboard aggregate view integration tests")
class DashboardAggregateIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates trip, readiness, and repair KPI views")
    void migrationCreatesDashboardViews() {
        assertEquals(4, jdbc.queryForObject("""
                select count(*) from information_schema.views
                where table_schema = current_schema()
                  and table_name in (
                    'dashboard_trip_intervals',
                    'dashboard_trips_per_day',
                    'dashboard_closed_ticket_repairs',
                    'dashboard_vehicle_readiness_intervals'
                  )
                """, Integer.class));
    }

    @Test
    @DisplayName("Aggregates trips, readiness intervals, and closed repairs over several weeks")
    void aggregatesSeededWeeksAndRespectsDateAndHubFilters() {
        Fixture fixture = fixture();
        seedHistory(fixture);

        assertEquals(2, jdbc.queryForObject("""
                select sum(trip_count) from dashboard_trips_per_day
                where municipality_id = ? and hub_id = ?
                  and trip_day >= date '2026-01-01' and trip_day < date '2026-01-15'
                """, Long.class, fixture.municipalityId(), fixture.firstHubId()));
        assertEquals(1, jdbc.queryForObject("""
                select sum(trip_count) from dashboard_trips_per_day
                where municipality_id = ? and hub_id = ?
                  and trip_day >= date '2026-01-01' and trip_day < date '2026-01-08'
                """, Long.class, fixture.municipalityId(), fixture.firstHubId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from dashboard_trips_per_day
                where municipality_id = ? and hub_id = ?
                  and trip_day >= date '2026-01-01' and trip_day < date '2026-01-15'
                """, Long.class, fixture.municipalityId(), fixture.secondHubId()));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from dashboard_closed_ticket_repairs
                where municipality_id = ?
                  and closed_at >= timestamptz '2026-01-01T00:00:00Z'
                  and closed_at < timestamptz '2026-01-15T00:00:00Z'
                """, Long.class, fixture.municipalityId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from dashboard_vehicle_readiness_intervals
                where vehicle_id = ? and ready_from = timestamptz '2026-01-01T08:00:00Z'
                  and ready_to = timestamptz '2026-01-01T10:00:00Z'
                """, Long.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Returns no aggregate rows for a period with no source data")
    void emptyPeriodHasNoRows() {
        Fixture fixture = fixture();

        assertEquals(0, jdbc.queryForObject("""
                select count(*) from dashboard_trips_per_day
                where municipality_id = ? and trip_day >= date '2027-01-01'
                  and trip_day < date '2027-02-01'
                """, Long.class, fixture.municipalityId()));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from dashboard_closed_ticket_repairs
                where municipality_id = ?
                  and closed_at >= timestamptz '2027-01-01T00:00:00Z'
                  and closed_at < timestamptz '2027-02-01T00:00:00Z'
                """, Long.class, fixture.municipalityId()));
    }

    private void seedHistory(Fixture fixture) {
        long reservationOne = reservation(fixture, "2026-01-01T10:00:00Z", "2026-01-01T11:00:00Z");
        long reservationTwo = reservation(fixture, "2026-01-08T09:00:00Z", "2026-01-08T10:00:00Z");
        long reservationOtherHub = reservation(fixture, "2026-01-08T12:00:00Z", "2026-01-08T13:00:00Z",
                fixture.secondHubId());
        trip(fixture, reservationOne, fixture.firstHubId(),
                "2026-01-01T10:00:00Z", "2026-01-01T11:00:00Z");
        trip(fixture, reservationTwo, fixture.firstHubId(),
                "2026-01-08T09:00:00Z", "2026-01-08T10:00:00Z");
        trip(fixture, reservationOtherHub, fixture.secondHubId(),
                "2026-01-08T12:00:00Z", "2026-01-08T13:00:00Z");

        jdbc.update("""
                insert into vehicle_status_event (vehicle_id, from_status, to_status, reason, occurred_at)
                values (?, null, 'AVAILABLE', 'registered', ?),
                       (?, 'AVAILABLE', 'IN_USE', 'trip started', ?),
                       (?, 'IN_USE', 'AVAILABLE', 'trip ended', ?)
                """, fixture.vehicleId(), timestamp("2026-01-01T00:00:00Z"),
                fixture.vehicleId(), timestamp("2026-01-01T10:00:00Z"),
                fixture.vehicleId(), timestamp("2026-01-01T11:00:00Z"));
        jdbc.update("""
                insert into availability_event (vehicle_id, from_status, to_status, reason, occurred_at)
                values (?, 'AVAILABLE', 'UNAVAILABLE', 'battery low', ?),
                       (?, 'UNAVAILABLE', 'AVAILABLE', 'battery charged', ?)
                """, fixture.vehicleId(), timestamp("2026-01-01T06:00:00Z"),
                fixture.vehicleId(), timestamp("2026-01-01T08:00:00Z"));

        ticket(fixture, "2026-01-01T12:00:00Z", "2026-01-02T12:00:00Z");
        ticket(fixture, "2026-01-13T00:00:00Z", "2026-01-14T12:00:00Z");
    }

    private long reservation(Fixture fixture, String startsAt, String endsAt) {
        return reservation(fixture, startsAt, endsAt, fixture.firstHubId());
    }

    private long reservation(Fixture fixture, String startsAt, String endsAt, long hubId) {
        return jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 'IN_PROGRESS', 120, 25, 15) returning id
                """, Long.class, fixture.municipalityId(), fixture.vehicleId(),
                fixture.workerId(), fixture.teamId(), timestamp(startsAt), timestamp(endsAt));
    }

    private void trip(Fixture fixture, long reservationId, long hubId, String startsAt, String endsAt) {
        jdbc.update("""
                insert into trip (
                    municipality_id, reservation_id, vehicle_id, user_id, origin_hub_id,
                    end_hub_id, started_at, ended_at, status
                ) values (?, ?, ?, ?, ?, ?, ?, ?, 'PAST')
                """, fixture.municipalityId(), reservationId, fixture.vehicleId(), fixture.workerId(),
                hubId, hubId, timestamp(startsAt), timestamp(endsAt));
    }

    private void ticket(Fixture fixture, String startedAt, String closedAt) {
        jdbc.update("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source,
                    started_at, resolved_at, closed_at
                ) values (?, ?, 'brake_failure', 'LOW', ?, 'CLOSED', 'MANUAL', ?, ?, ?)
                """, fixture.municipalityId(), fixture.vehicleId(), timestamp(closedAt),
                timestamp(startedAt), timestamp(closedAt), timestamp(closedAt));
    }

    private Fixture fixture() {
        String suffix = "dashboard-aggregate-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 60, 40, ?) returning id
                """, Long.class, suffix, municipalityId);
        long firstHubId = hub(municipalityId, suffix + "-first");
        long secondHubId = hub(municipalityId, suffix + "-second");
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    pending_maintenance, municipality_id
                ) values (?, ?, ?, 'AVAILABLE', true, false, false, ?) returning id
                """, Long.class, suffix, typeId, firstHubId, municipalityId);
        return new Fixture(municipalityId, teamId, workerId, firstHubId, secondHubId, vehicleId);
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private Timestamp timestamp(String instant) {
        return Timestamp.from(Instant.parse(instant));
    }

    private record Fixture(
            long municipalityId, long teamId, long workerId,
            long firstHubId, long secondHubId, long vehicleId) {
    }
}
