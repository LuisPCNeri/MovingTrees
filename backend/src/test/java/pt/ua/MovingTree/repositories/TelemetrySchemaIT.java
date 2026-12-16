package pt.ua.MovingTree.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
class TelemetrySchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Creates telemetry_event as a TimescaleDB hypertable")
    void createsTelemetryHypertable() {
        Boolean hypertable = jdbc.queryForObject("""
                select exists (
                    select 1 from timescaledb_information.hypertables
                    where hypertable_name = 'telemetry_event'
                )
                """, Boolean.class);

        assertEquals(Boolean.TRUE, hypertable);
        assertEquals("timescaledb", jdbc.queryForObject("""
                select extname from pg_extension where extname = 'timescaledb'
                """, String.class));
    }

    @Test
    @DisplayName("Stores telemetry events and aggregates them with time_bucket")
    void storesEventsAndAggregatesWithTimeBucket() {
        long vehicleId = vehicle("SCHEMA-BUCKET");

        insertEvent(vehicleId, "BATTERY", "{\"battery_level\": 42}", "2026-01-01T00:00:10Z", "2026-01-01T00:00:11Z");
        insertEvent(vehicleId, "BATTERY", "{\"battery_level\": 40}", "2026-01-01T00:00:50Z", "2026-01-01T00:00:52Z");
        insertEvent(vehicleId, "GPS", "{\"latitude\": 1, \"longitude\": 2, \"hub_id\": null, \"moving\": true}",
                "2026-01-01T00:02:05Z", "2026-01-01T00:02:06Z");

        List<Integer> counts = jdbc.queryForList("""
                select count(*) from telemetry_event
                where vehicle_id = ?
                group by time_bucket(INTERVAL '1 minute', event_time)
                order by time_bucket(INTERVAL '1 minute', event_time)
                """, Integer.class, vehicleId);

        assertEquals(List.of(2, 1), counts);
        assertEquals(3, jdbc.queryForObject(
                "select count(*) from telemetry_event where vehicle_id = ?", Integer.class, vehicleId));
    }

    @Test
    @DisplayName("Applies a 30 day retention policy to telemetry_event")
    void appliesRetentionPolicy() {
        Integer jobs = jdbc.queryForObject("""
                select count(*) from timescaledb_information.jobs
                where proc_name = 'policy_retention' and hypertable_name = 'telemetry_event'
                """, Integer.class);
        String config = jdbc.queryForObject("""
                select config::text from timescaledb_information.jobs
                where proc_name = 'policy_retention' and hypertable_name = 'telemetry_event'
                """, String.class);

        assertEquals(1, jobs);
        assertTrue(config.contains("30 days"), config);
    }

    @Test
    @DisplayName("Stores event time separately from received time")
    void storesEventTimeAndReceivedTime() {
        long vehicleId = vehicle("SCHEMA-DELAY");

        insertEvent(vehicleId, "LOCK", "{\"locked\": true}",
                "2026-01-01T00:00:00Z", "2026-01-01T00:00:04Z");

        assertEquals(4L, jdbc.queryForObject("""
                select extract(epoch from (received_at - event_time))::bigint
                from telemetry_event where vehicle_id = ?
                """, Long.class, vehicleId));
    }

    @Test
    @DisplayName("Keeps the latest telemetry state on the vehicle row")
    void keepsTelemetryStateOnVehicle() {
        long vehicleId = vehicle("SCHEMA-STATE");

        jdbc.update("""
                update vehicle
                set battery_percent = 42,
                    last_seen_at = ?,
                    last_event_type = 'BATTERY',
                    gps_latitude = 38.7,
                    gps_longitude = -9.1,
                    gps_hub_id = 'central-hub',
                    gps_moving = false,
                    locked = true,
                    last_fault_type = 'brake_failure',
                    last_fault_severity = 'critical'
                where id = ?
                """, java.sql.Timestamp.from(Instant.parse("2026-01-01T00:00:00Z")), vehicleId);

        assertEquals(42.0, jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, vehicleId));
        assertEquals("BATTERY", jdbc.queryForObject(
                "select last_event_type from vehicle where id = ?", String.class, vehicleId));
        assertEquals("brake_failure", jdbc.queryForObject(
                "select last_fault_type from vehicle where id = ?", String.class, vehicleId));
    }

    private long vehicle(String serial) {
        long municipalityId = municipality(jdbc, "schema-" + serial);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 60, ?) returning id
                """, Long.class, "type-" + serial, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, "hub-" + serial);
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
    }

    private void insertEvent(long vehicleId, String type, String payload, String eventTime, String receivedAt) {
        jdbc.update("""
                insert into telemetry_event
                    (vehicle_id, municipality_id, event_type, payload, event_time, received_at)
                select id, municipality_id, ?, ?::jsonb, ?, ? from vehicle where id = ?
                """, type, payload, java.sql.Timestamp.from(Instant.parse(eventTime)),
                java.sql.Timestamp.from(Instant.parse(receivedAt)), vehicleId);
    }
}
