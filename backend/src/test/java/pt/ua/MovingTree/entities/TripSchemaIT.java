package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DisplayName("Trip schema integration tests")
class TripSchemaIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Migration creates trip records with required relationships and lifecycle fields")
    void createsTripSchema() {
        Set<String> columns = jdbc.queryForList("""
                select column_name from information_schema.columns
                where table_schema = current_schema() and table_name = 'trip'
                """, String.class).stream().collect(Collectors.toSet());
        assertEquals(Set.of("id", "municipality_id", "reservation_id", "vehicle_id", "user_id",
                "origin_hub_id", "end_hub_id", "started_at", "ended_at", "distance_km", "status"), columns);
        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from pg_indexes where schemaname = current_schema()
                    and indexname = 'uq_trip_active_vehicle' and indexdef like '%WHERE%')
                """, Boolean.class));
        assertEquals(6, jdbc.queryForObject("""
                select count(*) from pg_constraint where conrelid = 'trip'::regclass
                    and contype = 'f'
                """, Integer.class));
        assertTrue(jdbc.queryForObject("""
                select exists(select 1 from pg_constraint where conrelid = 'trip'::regclass
                    and conname = 'ck_trip_distance_non_negative')
                """, Boolean.class));
    }
}
