package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Trip charge summary integration tests")
class TripChargeSummaryIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration exposes nonnegative deposit, overtime, and total charges")
    void migrationCreatesChargeColumnsAndSummaryView() {
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from information_schema.columns
                    where table_schema = current_schema() and table_name = 'reservation'
                      and column_name = 'deposit_charge'
                )
                """, Boolean.class));
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from information_schema.columns
                    where table_schema = current_schema() and table_name = 'reservation'
                      and column_name = 'overtime_charge'
                )
                """, Boolean.class));
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from information_schema.views
                    where table_schema = current_schema() and table_name = 'trip_charge_summary'
                )
                """, Boolean.class));
    }

    @Test
    @DisplayName("Charge query returns active and closed trips and calculates overtime totals")
    void queryReturnsChargesForScenarioTrips() {
        Fixture fixture = fixture();
        seedTrip(fixture, "IN_PROGRESS", "2030-01-08T10:00:00Z", 1, "12.50", "0.00");
        seedTrip(fixture, "COMPLETED", "2030-01-07T10:00:00Z", 2, "12.50", "0.00");
        seedTrip(fixture, "COMPLETED", "2030-01-05T10:00:00Z", 3, "12.50", "7.25");
        seedTrip(fixture, "COMPLETED", "2029-12-20T10:00:00Z", 4, "12.50", "0.00");

        Integer totalTrips = jdbc.queryForObject(
                "select count(*) from trip_charge_summary where user_id = ?", Integer.class, fixture.userId());
        List<ChargeRow> trips = jdbc.query("""
                select trip_id, status, start_at, hub_id, deposit_charge, overtime_charge, total_charge
                from trip_charge_summary
                where user_id = ? and start_at >= ? and start_at < ?
                order by start_at desc
                """, (rs, rowNum) -> new ChargeRow(
                rs.getLong("trip_id"),
                rs.getString("status"),
                rs.getObject("start_at", OffsetDateTime.class).toInstant(),
                rs.getLong("hub_id"),
                rs.getBigDecimal("deposit_charge"),
                rs.getBigDecimal("overtime_charge"),
                rs.getBigDecimal("total_charge")),
                fixture.userId(),
                OffsetDateTime.parse("2030-01-01T00:00:00Z"),
                OffsetDateTime.parse("2030-02-01T00:00:00Z"));

        assertEquals(4, totalTrips);
        assertEquals(3, trips.size());
        assertEquals(List.of("IN_PROGRESS", "COMPLETED", "COMPLETED"),
                trips.stream().map(ChargeRow::status).toList());
        assertEquals(List.of("2030-01-08T10:00:00Z", "2030-01-07T10:00:00Z", "2030-01-05T10:00:00Z"),
                trips.stream().map(row -> row.startAt().toString()).toList());
        assertEquals(3, trips.stream().map(ChargeRow::hubId).distinct().count());
        ChargeRow overtimeTrip = trips.get(2);
        assertEquals(new BigDecimal("12.50"), overtimeTrip.deposit());
        assertEquals(new BigDecimal("7.25"), overtimeTrip.overtime());
        assertEquals(new BigDecimal("19.75"), overtimeTrip.total());
    }

    private Fixture fixture() {
        String suffix = "trip-charge-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id", Long.class,
                municipalityId, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, suffix, municipalityId);
        long userId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        List<Long> vehicleIds = new ArrayList<>();
        for (int i = 1; i <= 4; i++) {
            long hubId = jdbc.queryForObject("""
                    insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                    """, Long.class, municipalityId, suffix + "-hub-" + i);
            vehicleIds.add(jdbc.queryForObject("""
                    insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                    values (?, ?, ?, 'AVAILABLE', ?) returning id
                    """, Long.class, suffix + "-vehicle-" + i, typeId, hubId, municipalityId));
        }
        return new Fixture(municipalityId, userId, teamId, vehicleIds);
    }

    private void seedTrip(Fixture fixture, String status, String startAt, int vehicleNumber,
            String deposit, String overtime) {
        Instant start = Instant.parse(startAt);
        jdbc.update("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot, deposit_charge, overtime_charge
                ) values (?, ?, ?, ?, ?, ?, ?, 120, 25, 15, ?, ?)
                """, fixture.municipalityId(), fixture.vehicleIds().get(vehicleNumber - 1), fixture.userId(),
                fixture.teamId(), OffsetDateTime.ofInstant(start, ZoneOffset.UTC),
                OffsetDateTime.ofInstant(start.plusSeconds(3_600), ZoneOffset.UTC), status,
                new BigDecimal(deposit), new BigDecimal(overtime));
    }

    private record Fixture(long municipalityId, long userId, long teamId, List<Long> vehicleIds) {
    }

    private record ChargeRow(long tripId, String status, Instant startAt, long hubId,
            BigDecimal deposit, BigDecimal overtime, BigDecimal total) {
    }
}
