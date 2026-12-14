package pt.ua.MovingTree.support;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;

public final class DashboardTestFixtures {
    private DashboardTestFixtures() {
    }

    public static MunicipalityFixture municipality(JdbcTemplate jdbc, String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix);
        long administratorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'MUNICIPAL_ADMINISTRATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        return new MunicipalityFixture(municipalityId, teamId, administratorId, suffix);
    }

    public static long hub(JdbcTemplate jdbc, MunicipalityFixture fixture, String suffix) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, fixture.municipalityId(), fixture.name() + "-" + suffix);
    }

    public static VehicleFixture vehicle(
            JdbcTemplate jdbc, MunicipalityFixture fixture, long hubId, String label) {
        String name = fixture.name() + "-" + label + "-" + UUID.randomUUID();
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 60, 40, ?) returning id
                """, Long.class, name, fixture.municipalityId());
        String serial = "MT-DASH-" + UUID.randomUUID();
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    battery_percent, pending_maintenance, municipality_id
                ) values (?, ?, ?, 'AVAILABLE', true, false, 80.0, false, ?) returning id
                """, Long.class, serial, typeId, hubId, fixture.municipalityId());
        return new VehicleFixture(vehicleId, serial, hubId);
    }

    public static long trip(
            JdbcTemplate jdbc,
            MunicipalityFixture fixture,
            VehicleFixture vehicle,
            long hubId,
            Instant start,
            Instant end) {
        long reservationId = jdbc.queryForObject("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at,
                    status, max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 'COMPLETED', 120, 25, 15) returning id
                """, Long.class,
                fixture.municipalityId(), vehicle.id(), fixture.administratorId(), fixture.teamId(),
                timestamp(start), timestamp(end));
        return jdbc.queryForObject("""
                insert into trip (
                    municipality_id, reservation_id, vehicle_id, user_id, origin_hub_id,
                    end_hub_id, started_at, ended_at, status
                ) values (?, ?, ?, ?, ?, ?, ?, ?, 'PAST') returning id
                """, Long.class,
                fixture.municipalityId(), reservationId, vehicle.id(), fixture.administratorId(),
                hubId, hubId, timestamp(start), timestamp(end));
    }

    public static void vehicleStatus(
            JdbcTemplate jdbc, long vehicleId, String from, String to, Instant at) {
        jdbc.update("""
                insert into vehicle_status_event (vehicle_id, from_status, to_status, reason, occurred_at)
                values (?, ?, ?, 'dashboard fixture', ?)
                """, vehicleId, from, to, timestamp(at));
    }

    public static void availability(
            JdbcTemplate jdbc, long vehicleId, String from, String to, Instant at) {
        jdbc.update("""
                insert into availability_event (vehicle_id, from_status, to_status, reason, occurred_at)
                values (?, ?, ?, 'dashboard fixture', ?)
                """, vehicleId, from, to, timestamp(at));
    }

    public static long ticket(
            JdbcTemplate jdbc,
            MunicipalityFixture fixture,
            VehicleFixture vehicle,
            Instant startedAt,
            Instant closedAt) {
        String status = closedAt == null ? "IN_PROGRESS" : "CLOSED";
        Instant resolvedAt = closedAt == null ? null : closedAt;
        return jdbc.queryForObject("""
                insert into maintenance_ticket (
                    municipality_id, vehicle_id, type, severity, deadline, status, source,
                    started_at, resolved_at, closed_at
                ) values (?, ?, 'brake_failure', 'LOW', ?, ?, 'MANUAL', ?, ?, ?)
                returning id
                """, Long.class,
                fixture.municipalityId(), vehicle.id(), timestamp(startedAt.plusSeconds(86400)),
                status, timestamp(startedAt), timestampNullable(resolvedAt), timestampNullable(closedAt));
    }

    public static MockHttpSession administratorSession(MunicipalityFixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.MUNICIPAL_ADMINISTRATOR);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.administratorId());
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, fixture.teamId());
        return session;
    }

    public static Timestamp timestamp(Instant value) {
        return Timestamp.from(value);
    }

    private static Timestamp timestampNullable(Instant value) {
        return value == null ? null : timestamp(value);
    }

    public record MunicipalityFixture(
            long municipalityId, long teamId, long administratorId, String name) {
    }

    public record VehicleFixture(long id, String serial, long hubId) {
    }
}
