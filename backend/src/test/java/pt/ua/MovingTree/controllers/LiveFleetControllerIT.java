package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.domain.TelemetryEvent;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.TelemetryEventType;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.telemetry.TelemetryEventProcessor;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LiveFleetControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private TelemetryEventProcessor processor;
    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("Returns the live fleet for the caller's municipality")
    void returnsLiveFleet() throws Exception {
        Fixture fixture = fixture("live-ok");
        process(fixture, 42.0, Instant.parse("2026-01-01T00:00:00Z"));

        mockMvc.perform(get("/fleet/live").session(session(fixture.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(fixture.vehicleId()))
                .andExpect(jsonPath("$[0].uniqueSerial").value(fixture.serial()))
                .andExpect(jsonPath("$[0].batteryPercent").value(42.0));
    }

    @Test
    @DisplayName("Rejects live fleet access for non fleet operators")
    void rejectsNonFleetOperator() throws Exception {
        Fixture fixture = fixture("live-forbidden");

        mockMvc.perform(get("/fleet/live").session(session(fixture.municipalityId(), AppUserRole.FIELD_WORKER)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A municipality does not see vehicles from another municipality")
    @Requirement("MT-44")
    void isolatesMunicipalities() throws Exception {
        Fixture a = fixture("live-iso-a");
        Fixture b = fixture("live-iso-b");

        mockMvc.perform(get("/fleet/live").session(session(a.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value(a.serial()));
    }

    @Test
    @DisplayName("The most recent telemetry event prevails in the live fleet")
    @Requirement("MT-44")
    void latestTelemetryEventPrevails() throws Exception {
        Fixture fixture = fixture("live-latest");
        process(fixture, 30.0, Instant.parse("2026-01-01T00:00:00Z"));
        process(fixture, 42.0, Instant.parse("2026-01-01T00:01:00Z"));
        entityManager.flush();

        mockMvc.perform(get("/fleet/live").session(session(fixture.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].batteryPercent").value(42.0))
                .andExpect(jsonPath("$[0].lastEventType").value("BATTERY"));
    }

    private void process(Fixture fixture, double battery, Instant eventTime) {
        processor.accept(new TelemetryEvent(
                fixture.municipalityName(),
                fixture.serial(),
                TelemetryEventType.BATTERY,
                Map.of("battery_level", battery),
                eventTime,
                eventTime.plusSeconds(1)));
    }

    private Fixture fixture(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = municipality(jdbc, suffix);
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
        return new Fixture(municipalityId, vehicleId, serial, suffix);
    }

    private MockHttpSession session(long municipalityId) {
        return session(municipalityId, AppUserRole.FLEET_OPERATOR);
    }

    private MockHttpSession session(long municipalityId, AppUserRole role) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }

    private record Fixture(long municipalityId, long vehicleId, String serial, String municipalityName) {
    }
}
