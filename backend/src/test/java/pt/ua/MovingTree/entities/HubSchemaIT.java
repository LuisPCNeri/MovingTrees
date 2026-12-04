package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Hub schema integration tests")
class HubSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private HubRepository hubRepository;

    @Test
    @DisplayName("Applies the hub schema migration and makes vehicle assignment nullable")
    void appliesHubSchemaMigration() {
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from flyway_schema_history
                    where version = '8' and success = true
                )
                """, Boolean.class));
        assertEquals(List.of(
                        "created_at",
                        "green_space",
                        "id",
                        "latitude",
                        "longitude",
                        "max_occupancy",
                        "min_occupancy",
                        "municipality_id",
                        "name"),
                jdbc.queryForList("""
                        select column_name from information_schema.columns
                        where table_schema = current_schema() and table_name = 'hub'
                        order by column_name
                        """, String.class));
        assertEquals("YES", jdbc.queryForObject("""
                select is_nullable from information_schema.columns
                where table_schema = current_schema() and table_name = 'vehicle' and column_name = 'hub_id'
                """, String.class));
        assertFalse(jdbc.queryForObject("""
                select exists (
                    select 1 from information_schema.columns
                    where table_schema = current_schema() and table_name = 'hub' and column_name = 'occupancy'
                )
                """, Boolean.class));
    }

    @Test
    @DisplayName("Creates municipality and vehicle hub foreign keys with municipality ownership enforced")
    void createsHubAndVehicleForeignKeys() {
        assertTrue(jdbc.queryForObject("""
                select exists (
                    select 1 from information_schema.key_column_usage k
                    join information_schema.constraint_column_usage r
                      on r.constraint_catalog = k.constraint_catalog
                     and r.constraint_schema = k.constraint_schema
                     and r.constraint_name = k.constraint_name
                    where k.table_schema = current_schema()
                      and k.table_name = 'hub'
                      and k.constraint_name = 'fk_hub_municipality'
                      and k.column_name = 'municipality_id'
                      and r.table_name = 'municipality'
                      and r.column_name = 'id'
                )
                """, Boolean.class));
        assertEquals(List.of("hub_id", "municipality_id"), jdbc.queryForList("""
                select column_name from information_schema.key_column_usage
                where table_schema = current_schema() and table_name = 'vehicle'
                  and constraint_name = 'fk_vehicle_hub_municipality'
                order by ordinal_position
                """, String.class));

        long municipalityA = municipality(jdbc, "hub-schema-owner");
        long municipalityB = municipality(jdbc, "hub-schema-foreign");
        long hubId = hub(municipalityB, "foreign hub");
        long vehicleTypeId = vehicleType(municipalityA);
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('HUB-FK-CROSS-MUNICIPALITY', ?, ?, 'AVAILABLE', ?)
                """, vehicleTypeId, hubId, municipalityA));
    }

    @Test
    @DisplayName("Enforces hub name uniqueness within a municipality only")
    void enforcesMunicipalityScopedHubNameUniqueness() {
        long municipalityA = municipality(jdbc, "hub-schema-unique-a");
        long municipalityB = municipality(jdbc, "hub-schema-unique-b");
        hub(municipalityA, "Central");

        assertThrows(DataIntegrityViolationException.class, () -> hub(municipalityA, "Central"));
        assertTrue(hub(municipalityB, "Central") > 0);
    }

    @Test
    @DisplayName("Counts assigned non-deleted vehicles from the database without storing occupancy")
    void countsAssignedVehiclesFromTheDatabase() {
        long municipalityId = municipality(jdbc, "hub-schema-occupancy");
        long hubA = hub(municipalityId, "occupancy-a");
        long hubB = hub(municipalityId, "occupancy-b");
        long vehicleTypeId = vehicleType(municipalityId);
        insertVehicle("HUB-OCCUPANCY-A1", vehicleTypeId, hubA, municipalityId);
        insertVehicle("HUB-OCCUPANCY-A2", vehicleTypeId, hubA, municipalityId);
        insertVehicle("HUB-OCCUPANCY-A3", vehicleTypeId, hubA, municipalityId);
        insertVehicle("HUB-OCCUPANCY-B1", vehicleTypeId, hubB, municipalityId);
        jdbc.update("update vehicle set deleted = true where unique_serial = 'HUB-OCCUPANCY-A3'");

        assertEquals(2, hubRepository.countVehiclesByHubId(hubA));
        assertEquals(1, hubRepository.countVehiclesByHubId(hubB));
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long vehicleType(long municipalityId) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, "hub-schema-type-" + municipalityId, municipalityId);
    }

    private void insertVehicle(String serial, long vehicleTypeId, long hubId, long municipalityId) {
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?)
                """, serial, vehicleTypeId, hubId, municipalityId);
    }
}
