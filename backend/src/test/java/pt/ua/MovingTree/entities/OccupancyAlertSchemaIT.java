package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Occupancy alert schema integration tests")
class OccupancyAlertSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates hub occupancy limits and the occupancy alert table")
    void migrationCreatesHubOccupancyLimitsAndAlertTable() {
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from flyway_schema_history
                    where version = '11' and success = true
                )
                """, Boolean.class));

        assertTrue(columns("hub").containsAll(Set.of("min_occupancy", "max_occupancy")));
        assertEquals("YES", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'hub'
                  and column_name = 'min_occupancy'
                """, String.class));
        assertEquals("integer", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'hub'
                  and column_name = 'max_occupancy'
                """, String.class));

        assertEquals(Set.of("id", "hub_id", "limit_type", "raised_at", "cleared_at"),
                columns("occupancy_alert"));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'occupancy_alert'
                  and column_name = 'limit_type'
                """, String.class));
        assertEquals("YES", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'occupancy_alert'
                  and column_name = 'cleared_at'
                """, String.class));
        assertEquals("timestamp with time zone", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'occupancy_alert'
                  and column_name = 'raised_at'
                """, String.class));

        assertTrue(constraints("occupancy_alert").containsAll(Set.of(
                "occupancy_alert_pkey",
                "fk_occupancy_alert_hub",
                "ck_occupancy_alert_limit_type",
                "ck_occupancy_alert_cleared_after_raised")));
        assertTrue(indexes("occupancy_alert").containsAll(
                Set.of("uq_occupancy_alert_active", "ix_occupancy_alert_hub_raised")));

        String activeIndexDefinition = jdbc.queryForObject("""
                select indexdef from pg_indexes
                where schemaname = current_schema() and tablename = 'occupancy_alert'
                  and indexname = 'uq_occupancy_alert_active'
                """, String.class);
        assertTrue(activeIndexDefinition.contains("UNIQUE"));
        assertTrue(activeIndexDefinition.contains("cleared_at IS NULL"));
    }

    @Test
    @DisplayName("Allows only one active alert per hub and limit type")
    void allowsOnlyOneActiveAlertPerHubAndLimitType() {
        long municipalityId = municipality(jdbc, "occupancy-alert-unique");
        long hubId = hub(municipalityId, "occupancy-alert-unique-hub");
        long otherHubId = hub(municipalityId, "occupancy-alert-unique-other-hub");

        long minimumAlertId = insertActiveAlert(hubId, "MINIMUM");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertActiveAlert(hubId, "MINIMUM"));
        insertActiveAlert(hubId, "MAXIMUM");
        insertActiveAlert(otherHubId, "MINIMUM");

        jdbc.update("""
                update occupancy_alert set cleared_at = CURRENT_TIMESTAMP where id = ?
                """, minimumAlertId);
        insertActiveAlert(hubId, "MINIMUM");
    }

    @Test
    @DisplayName("Enforces alert value constraints and hub occupancy limits")
    void enforcesAlertValueConstraintsAndHubOccupancyLimits() {
        long municipalityId = municipality(jdbc, "occupancy-alert-constraints");
        long hubId = hub(municipalityId, "occupancy-alert-constraints-hub");

        assertThrows(DataIntegrityViolationException.class,
                () -> insertActiveAlert(hubId, "UNKNOWN"));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertAlert(hubId, "MINIMUM", "2024-01-02T08:00:00Z", "2024-01-01T08:00:00Z"));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertHubWithLimits(municipalityId, "negative-min", -1, 5));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertHubWithLimits(municipalityId, "invalid-range", 5, 2));

        insertHubWithLimits(municipalityId, "valid-range", 2, 5);
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private void insertHubWithLimits(
            long municipalityId, String name, int minOccupancy, int maxOccupancy) {
        jdbc.update("""
                insert into hub (municipality_id, name, latitude, longitude, min_occupancy, max_occupancy)
                values (?, ?, 0, 0, ?, ?)
                """, municipalityId, name, minOccupancy, maxOccupancy);
    }

    private long insertActiveAlert(long hubId, String limitType) {
        return jdbc.queryForObject("""
                insert into occupancy_alert (hub_id, limit_type)
                values (?, ?) returning id
                """, Long.class, hubId, limitType);
    }

    private void insertAlert(long hubId, String limitType, String raisedAt, String clearedAt) {
        jdbc.update("""
                insert into occupancy_alert (hub_id, limit_type, raised_at, cleared_at)
                values (?, ?, ?::timestamptz, ?::timestamptz)
                """, hubId, limitType, raisedAt, clearedAt);
    }

    private Set<String> columns(String table) {
        return jdbc.queryForList("""
                select column_name from information_schema.columns
                where table_schema = current_schema() and table_name = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }

    private Set<String> constraints(String table) {
        return jdbc.queryForList("""
                select constraint_name from information_schema.table_constraints
                where table_schema = current_schema() and table_name = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }

    private Set<String> indexes(String table) {
        return jdbc.queryForList("""
                select indexname from pg_indexes
                where schemaname = current_schema() and tablename = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }
}
