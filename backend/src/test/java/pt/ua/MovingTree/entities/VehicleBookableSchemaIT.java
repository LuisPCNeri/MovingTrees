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
@DisplayName("Bookable vehicle schema and index integration tests")
class VehicleBookableSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration V12 adds bookable columns, constraints, and supporting indexes")
    void migrationAddsBookableColumnsConstraintsAndIndexes() {
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from flyway_schema_history
                    where version = '12' and success = true
                )
                """, Boolean.class));

        assertTrue(columns("vehicle").containsAll(Set.of("battery_percent", "pending_maintenance")));
        assertEquals("YES", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle'
                  and column_name = 'battery_percent'
                """, String.class));
        assertEquals("double precision", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle'
                  and column_name = 'battery_percent'
                """, String.class));
        assertEquals("NO", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle'
                  and column_name = 'pending_maintenance'
                """, String.class));
        assertEquals("false", jdbc.queryForObject("""
                select column_default from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle'
                  and column_name = 'pending_maintenance'
                """, String.class));

        assertTrue(constraints("vehicle").contains("ck_vehicle_battery_percent"));

        assertTrue(indexes("vehicle").containsAll(Set.of(
                "ix_vehicle_bookable_lookup",
                "ix_vehicle_bookable_battery",
                "ix_vehicle_municipality_maintenance")));
        assertTrue(indexes("vehicle_type").containsAll(Set.of(
                "ix_vehicle_type_municipality_specs",
                "ix_vehicle_type_municipality_autonomy")));

        String lookupDef = indexDef("vehicle", "ix_vehicle_bookable_lookup");
        assertTrue(lookupDef.contains("municipality_id, hub_id, vehicle_type_id, battery_percent"));
        assertTrue(lookupDef.contains("deleted = false"));
        assertTrue(lookupDef.contains("active = true"));
        assertTrue(lookupDef.contains("pending_maintenance = false"));

        String batteryDef = indexDef("vehicle", "ix_vehicle_bookable_battery");
        assertTrue(batteryDef.contains("municipality_id, battery_percent"));
        assertTrue(batteryDef.contains("pending_maintenance = false"));

        String maintenanceDef = indexDef("vehicle", "ix_vehicle_municipality_maintenance");
        assertTrue(maintenanceDef.contains("municipality_id, pending_maintenance, status"));
        assertTrue(maintenanceDef.contains("deleted = false"));

        String specsDef = indexDef("vehicle_type", "ix_vehicle_type_municipality_specs");
        assertTrue(specsDef.contains("municipality_id, max_load, autonomy"));
    }

    @Test
    @DisplayName("Enforces valid battery percentage bounds and non-null pending_maintenance")
    void enforcesBatteryBoundsAndMaintenanceFlagNotNull() {
        long municipalityId = municipality(jdbc, "vehicle-bookable-constraints");
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, 'constraints-hub', 0, 0) returning id
                """, Long.class, municipalityId);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('constraints-type', 500, 50, 40, ?) returning id
                """, Long.class, municipalityId);

        insertVehicle("VB-ZERO", typeId, hubId, municipalityId, 0.0, false);
        insertVehicle("VB-FULL", typeId, hubId, municipalityId, 100.0, true);
        insertVehicle("VB-NULL", typeId, hubId, municipalityId, null, false);

        assertThrows(DataIntegrityViolationException.class,
                () -> insertVehicle("VB-NEG", typeId, hubId, municipalityId, -0.1, false));
        assertThrows(DataIntegrityViolationException.class,
                () -> insertVehicle("VB-OVER", typeId, hubId, municipalityId, 100.1, false));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id, pending_maintenance)
                values ('VB-NULL-MAINT', ?, ?, 'AVAILABLE', ?, null)
                """, typeId, hubId, municipalityId));
    }

    private void insertVehicle(
            String serial,
            long typeId,
            long hubId,
            long municipalityId,
            Double batteryPercent,
            boolean pendingMaintenance) {
        jdbc.update("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, municipality_id, battery_percent, pending_maintenance
                )
                values (?, ?, ?, 'AVAILABLE', ?, ?, ?)
                """, serial, typeId, hubId, municipalityId, batteryPercent, pendingMaintenance);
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

    private String indexDef(String table, String indexName) {
        return jdbc.queryForObject("""
                select indexdef from pg_indexes
                where schemaname = current_schema() and tablename = ? and indexname = ?
                """, String.class, table, indexName);
    }
}
