package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
@DisplayName("Vehicle schema integration tests")
class VehicleSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates vehicle tables, columns, and constraints")
    void migrationCreatesVehicleTablesColumnsAndConstraints() {
        assertEquals(Set.of("hub", "vehicle_type", "vehicle"), jdbc.queryForList("""
                select table_name from information_schema.tables
                where table_schema = current_schema()
                  and table_name in ('hub', 'vehicle_type', 'vehicle')
                """, String.class).stream().collect(Collectors.toSet()));

        assertEquals(Set.of("id", "name", "battery_capacity", "max_load", "autonomy", "municipality_id"),
                columns("vehicle_type"));
        assertEquals(Set.of("id", "unique_serial", "vehicle_type_id", "hub_id", "status", "deleted", "active",
                        "battery_percent", "pending_maintenance", "municipality_id",
                        "last_seen_at", "last_event_type", "gps_latitude", "gps_longitude", "gps_hub_id",
                        "gps_moving", "locked", "last_fault_type", "last_fault_severity"),
                columns("vehicle"));
        assertEquals("integer", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle_type'
                  and column_name = 'battery_capacity'
                """, String.class));
        assertEquals("boolean", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle' and column_name = 'deleted'
                """, String.class));
        assertEquals("boolean", jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle' and column_name = 'active'
                """, String.class));

        Set<String> constraints = jdbc.queryForList("""
                select constraint_name from information_schema.table_constraints
                where table_schema = current_schema() and table_name in ('vehicle_type', 'vehicle')
                """, String.class).stream().collect(Collectors.toSet());
        assertTrue(constraints.containsAll(Set.of(
                "uq_vehicle_type_name", "uq_vehicle_unique_serial",
                "ck_vehicle_type_battery_capacity", "ck_vehicle_type_max_load", "ck_vehicle_type_autonomy",
                "fk_vehicle_vehicle_type", "fk_vehicle_hub_municipality", "fk_vehicle_municipality",
                "fk_vehicle_type_municipality")));

        assertEquals(4, jdbc.queryForObject("""
                select count(*) from information_schema.key_column_usage
                where table_schema = current_schema() and table_name = 'vehicle'
                  and constraint_name in (
                    'fk_vehicle_vehicle_type', 'fk_vehicle_hub_municipality', 'fk_vehicle_municipality'
                  )
                """, Integer.class));
        assertEquals("false", jdbc.queryForObject("""
                select column_default from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle' and column_name = 'deleted'
                """, String.class));
        assertEquals("true", jdbc.queryForObject("""
                select column_default from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle' and column_name = 'active'
                """, String.class));
    }

    @Test
    @DisplayName("Unique serials and positive vehicle characteristics are enforced")
    void uniqueSerialAndPositiveCharacteristicsAreEnforced() {
        long municipalityId = municipality(jdbc, "vehicle-schema-unique");
        long hubId = hub(municipalityId, "unique-hub");
        long typeId = vehicleType(municipalityId, "Unique Type", 10, 10, 10);
        assertThrows(DataIntegrityViolationException.class,
                () -> vehicleType(municipalityId, "Unique Type", 20, 20, 20));
        insertVehicle("duplicate-serial", typeId, hubId, municipalityId);
        assertThrows(DataIntegrityViolationException.class,
                () -> insertVehicle("duplicate-serial", typeId, hubId, municipalityId));

        int serial = 0;
        for (String column : new String[] {"battery_capacity", "max_load", "autonomy"}) {
            for (int invalid : new int[] {0, -1}) {
                String name = "invalid-" + column + "-" + invalid + "-" + serial++;
                assertThrows(DataIntegrityViolationException.class,
                        () -> vehicleType(municipalityId, name,
                                column.equals("battery_capacity") ? invalid : 10,
                                column.equals("max_load") ? invalid : 10,
                                column.equals("autonomy") ? invalid : 10));
            }
        }
    }

    @Test
    @DisplayName("Soft delete retains all vehicle foreign keys")
    void softDeleteRetainsAllVehicleForeignKeys() {
        long municipalityId = municipality(jdbc, "vehicle-schema-soft-delete");
        long hubId = hub(municipalityId, "soft-delete-hub");
        long typeId = vehicleType(municipalityId, "Soft Delete Type", 10, 10, 10);
        long vehicleId = insertVehicle("soft-delete-serial", typeId, hubId, municipalityId);

        jdbc.update("update vehicle set deleted = true where id = ?", vehicleId);

        assertTrue(jdbc.queryForObject("""
                select deleted from vehicle where id = ?
                """, Boolean.class, vehicleId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle v
                join vehicle_type vt on vt.id = v.vehicle_type_id
                join hub h on h.id = v.hub_id
                join municipality m on m.id = v.municipality_id
                where v.id = ? and vt.id = ? and h.id = ? and m.id = ?
                """, Integer.class, vehicleId, typeId, hubId, municipalityId));
        assertNotNull(jdbc.queryForObject("select vehicle_type_id from vehicle where id = ?", Long.class, vehicleId));
    }

    private Set<String> columns(String table) {
        return jdbc.queryForList("""
                select column_name from information_schema.columns
                where table_schema = current_schema() and table_name = ?
                """, String.class, table).stream().collect(Collectors.toSet());
    }

    private long hub(long municipalityId, String code) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, code);
    }

    private long vehicleType(long municipalityId, String name, int capacity, int load, int autonomy) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, name, capacity, load, autonomy, municipalityId);
    }

    private long insertVehicle(String serial, long typeId, long hubId, long municipalityId) {
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
    }
}
