package pt.ua.MovingTree.services.telemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
class TelemetryEventProcessorIT extends PostgresIntegrationTest {
    private static final Instant EVENT_TIME = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant RECEIVED_AT = Instant.parse("2026-01-01T00:00:02Z");

    @Autowired
    private TelemetryEventProcessor processor;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("Updates the vehicle state and stores telemetry history")
    @Requirement("MT-44")
    void updatesVehicleStateAndStoresHistory() {
        Fixture fixture = fixture("processor-update");

        boolean accepted = processor.accept(batteryEvent(fixture.municipalityName(), fixture.serial(), 42.0));

        assertTrue(accepted);
        entityManager.flush();
        assertEquals(42.0, jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, fixture.vehicleId()));
        assertEquals("BATTERY", jdbc.queryForObject(
                "select last_event_type from vehicle where id = ?", String.class, fixture.vehicleId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from telemetry_event
                where vehicle_id = ? and event_type = 'BATTERY'
                  and payload->>'battery_level' = '42.0'
                  and received_at > event_time
                """, Integer.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Rejects telemetry belonging to another municipality")
    @Requirement("MT-44")
    void rejectsTelemetryFromAnotherMunicipality() {
        Fixture fixture = fixture("processor-guard");

        boolean accepted = processor.accept(batteryEvent("another-municipality", fixture.serial(), 42.0));

        assertFalse(accepted);
        assertNull(jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, fixture.vehicleId()));
        assertEquals(0, eventCount(fixture.vehicleId()));
    }

    @Test
    @DisplayName("Does not corrupt state when the same event is delivered twice")
    @Requirement("MT-44")
    void ignoresDuplicatedEvent() {
        Fixture fixture = fixture("processor-duplicate");
        TelemetryEvent event = batteryEvent(fixture.municipalityName(), fixture.serial(), 42.0);

        assertTrue(processor.accept(event));
        assertFalse(processor.accept(event));
        entityManager.flush();

        assertEquals(1, eventCount(fixture.vehicleId()));
        assertEquals(42.0, jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, fixture.vehicleId()));
    }

    @Test
    @DisplayName("Stores a late event without replacing newer vehicle state")
    void keepsNewerStateForLateEvent() {
        Fixture fixture = fixture("processor-late");
        jdbc.update("""
                update vehicle set last_seen_at = ?, last_event_type = 'LOCK'
                where id = ?
                """, java.sql.Timestamp.from(EVENT_TIME.plusSeconds(60)), fixture.vehicleId());

        assertTrue(processor.accept(batteryEvent(fixture.municipalityName(), fixture.serial(), 42.0)));
        entityManager.flush();

        assertEquals(1, eventCount(fixture.vehicleId()));
        assertNull(jdbc.queryForObject(
                "select battery_percent from vehicle where id = ?", Double.class, fixture.vehicleId()));
        assertEquals("LOCK", jdbc.queryForObject(
                "select last_event_type from vehicle where id = ?", String.class, fixture.vehicleId()));
    }

    private int eventCount(long vehicleId) {
        return jdbc.queryForObject(
                "select count(*) from telemetry_event where vehicle_id = ?", Integer.class, vehicleId);
    }

    private TelemetryEvent batteryEvent(String municipality, String serial, double level) {
        return new TelemetryEvent(
                municipality,
                serial,
                TelemetryEventType.BATTERY,
                Map.of("battery_level", level),
                EVENT_TIME,
                RECEIVED_AT);
    }

    private Fixture fixture(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 60, ?) returning id
                """, Long.class, "type-" + suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, "hub-" + suffix);
        String serial = "V-" + suffix;
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
        return new Fixture(municipalityId, suffix, serial, vehicleId);
    }

    private record Fixture(long municipalityId, String municipalityName, String serial, long vehicleId) {
    }
}
