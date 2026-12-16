package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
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
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TelemetryHistoryControllerIT extends PostgresIntegrationTest {
    private static final Instant FROM = Instant.parse("2026-01-01T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Returns raw telemetry events for a short range ordered newest first")
    void returnsRawEventsNewestFirst() throws Exception {
        Fixture fixture = fixture("history-raw");
        insertEvent(fixture.vehicleId(), "BATTERY", "{\"battery_level\": 40}", FROM.plusSeconds(600));
        insertEvent(fixture.vehicleId(), "GPS",
                "{\"latitude\": 1, \"longitude\": 2, \"hub_id\": null, \"moving\": false}",
                FROM.plusSeconds(900));

        mockMvc.perform(get("/vehicles/{id}/telemetry", fixture.vehicleId())
                        .param("from", FROM.toString())
                        .param("to", FROM.plus(Duration.ofHours(1)).toString())
                        .session(session(fixture.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aggregated").value(false))
                .andExpect(jsonPath("$.events.totalElements").value(2))
                .andExpect(jsonPath("$.events.content[0].type").value("GPS"))
                .andExpect(jsonPath("$.events.content[1].type").value("BATTERY"));
    }

    @Test
    @DisplayName("Filters telemetry by type and paginates the results")
    void filtersByTypeAndPaginates() throws Exception {
        Fixture fixture = fixture("history-filter");
        insertEvent(fixture.vehicleId(), "BATTERY", "{\"battery_level\": 40}", FROM.plusSeconds(60));
        insertEvent(fixture.vehicleId(), "GPS",
                "{\"latitude\": 1, \"longitude\": 2, \"hub_id\": null, \"moving\": false}",
                FROM.plusSeconds(120));
        insertEvent(fixture.vehicleId(), "GPS",
                "{\"latitude\": 2, \"longitude\": 3, \"hub_id\": null, \"moving\": true}",
                FROM.plusSeconds(180));

        mockMvc.perform(get("/vehicles/{id}/telemetry", fixture.vehicleId())
                        .param("from", FROM.toString())
                        .param("to", FROM.plus(Duration.ofHours(1)).toString())
                        .param("type", "GPS")
                        .param("page", "0")
                        .param("size", "1")
                        .session(session(fixture.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.events.totalElements").value(2))
                .andExpect(jsonPath("$.events.content.length()").value(1))
                .andExpect(jsonPath("$.events.content[0].type").value("GPS"));
    }

    @Test
    @DisplayName("Rejects an invalid telemetry range")
    void rejectsInvalidRange() throws Exception {
        Fixture fixture = fixture("history-invalid");

        mockMvc.perform(get("/vehicles/{id}/telemetry", fixture.vehicleId())
                        .param("from", FROM.plus(Duration.ofHours(1)).toString())
                        .param("to", FROM.toString())
                        .session(session(fixture.municipalityId())))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/vehicles/{id}/telemetry", fixture.vehicleId())
                        .param("from", FROM.toString())
                        .session(session(fixture.municipalityId())))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Does not expose telemetry history of another municipality")
    @Requirement("MT-44")
    void rejectsForeignVehicle() throws Exception {
        Fixture fixture = fixture("history-foreign");
        Fixture foreign = fixture("history-foreign-b");

        mockMvc.perform(get("/vehicles/{id}/telemetry", foreign.vehicleId())
                        .param("from", FROM.toString())
                        .param("to", FROM.plus(Duration.ofHours(1)).toString())
                        .session(session(fixture.municipalityId())))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Aggregates a long telemetry range into time buckets")
    @Requirement("MT-44")
    void aggregatesLongRangeIntoBuckets() throws Exception {
        Fixture fixture = fixture("history-aggregated");
        for (int i = 0; i < 96; i++) {
            insertEvent(fixture.vehicleId(), "BATTERY",
                    "{\"battery_level\": " + (40 + i % 10) + "}", FROM.plus(Duration.ofMinutes(30L * i)));
        }

        mockMvc.perform(get("/vehicles/{id}/telemetry", fixture.vehicleId())
                        .param("from", FROM.toString())
                        .param("to", FROM.plus(Duration.ofDays(2)).toString())
                        .param("size", "100")
                        .session(session(fixture.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.aggregated").value(true))
                .andExpect(jsonPath("$.bucketSize").value("1 hour"))
                .andExpect(jsonPath("$.events.totalElements").value(48))
                .andExpect(jsonPath("$.events.content[0].eventCount").value(2))
                .andExpect(jsonPath("$.events.content[0].averageBatteryLevel").isNumber());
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
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, "V-" + suffix, typeId, hubId, municipalityId);
        return new Fixture(municipalityId, vehicleId);
    }

    private void insertEvent(long vehicleId, String type, String payload, Instant eventTime) {
        jdbc.update("""
                insert into telemetry_event
                    (vehicle_id, municipality_id, event_type, payload, event_time, received_at)
                select id, municipality_id, ?, ?::jsonb, ?, ? from vehicle where id = ?
                """, type, payload, Timestamp.from(eventTime),
                Timestamp.from(eventTime.plusSeconds(1)), vehicleId);
    }

    private MockHttpSession session(long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }

    private record Fixture(long municipalityId, long vehicleId) {
    }
}
