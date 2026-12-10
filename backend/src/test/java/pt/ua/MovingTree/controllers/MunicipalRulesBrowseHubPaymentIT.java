package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Municipal rules browse, hub, and payment integration tests")
class MunicipalRulesBrowseHubPaymentIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BatteryTelemetryStore batteryStore;

    @Test
    @DisplayName("Hides restricted utility tricycles from browse and recommendations")
    @Requirement("MT-50")
    void hidesRestrictedTypeFromBrowseAndRecommendation() throws Exception {
        Fixture fixture = fixture("rules-browse", List.of("Cargo Bike", "Utility Tricycle"));
        long restrictedTypeId = fixture.vehicleTypeIds().get(1);
        updateRules(fixture, 120, 25, 2, 5, "0.00", """
                [{"teamId":%d,"vehicleTypeIds":[%d]}]
                """.formatted(fixture.teamId(), restrictedTypeId));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", fixture.hubId()).session(workerSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].type.name").value(org.hamcrest.Matchers.containsString("Cargo Bike")));

        mockMvc.perform(post("/recommendations").session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.hubId() + ",\"loadKg\":10,\"distanceKm\":5}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles.length()").value(1))
                .andExpect(jsonPath("$.vehicles[0].type").value(org.hamcrest.Matchers.containsString("Cargo Bike")));
    }

    @Test
    @DisplayName("Applies new hub alert thresholds and deposit amounts")
    @Requirement("MT-50")
    void appliesNewHubThresholdsAndPaymentAmount() throws Exception {
        Fixture fixture = fixture("rules-hub-payment",
                List.of("Cargo Bike", "Cargo Bike", "Cargo Bike", "Cargo Bike"));
        updateRules(fixture, 120, 25, 2, 3, "5.50", "[]");

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from occupancy_alert
                where hub_id = ? and limit_type = 'MAXIMUM' and cleared_at is null
                """, Integer.class, fixture.hubId()));
        assertEquals(2, jdbc.queryForObject(
                "select min_occupancy from hub where id = ?", Integer.class, fixture.hubId()));
        assertEquals(3, jdbc.queryForObject(
                "select max_occupancy from hub where id = ?", Integer.class, fixture.hubId()));

        String serial = fixture.serials().getFirst();
        batteryStore.update(fixture.municipalityName(), serial, 80.0, Instant.now());
        mockMvc.perform(post("/reservations/immediate")
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleIds().getFirst()
                                + ",\"durationMinutes\":30}"))
                .andExpect(status().isCreated());

        assertEquals(new java.math.BigDecimal("5.50"), jdbc.queryForObject("""
                select amount from ledger_entry where municipality_id = ?
                  and entry_type = 'DEPOSIT_HOLD'
                """, java.math.BigDecimal.class, fixture.municipalityId()));
    }

    private void updateRules(
            Fixture fixture, int maxDuration, int minBattery, int hubMin, int hubMax,
            String deposit, String restrictions) throws Exception {
        mockMvc.perform(put("/municipalities/me/rules").session(adminSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxTripDurationMinutes": %d,
                                  "minimumBatteryPercent": %d,
                                  "pickupWindowMinutes": 15,
                                  "hubMinimumOccupancy": %d,
                                  "hubMaximumOccupancy": %d,
                                  "depositAmount": %s,
                                  "overtimeRatePerMinute": 0.50,
                                  "availabilityTargetPercent": 90,
                                  "restrictedVehicleTypes": %s
                                }
                                """.formatted(maxDuration, minBattery, hubMin, hubMax, deposit, restrictions)))
                .andExpect(status().isOk());
    }

    private Fixture fixture(String prefix, List<String> typeNames) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix);
        long administratorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'MUNICIPAL_ADMINISTRATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix + "-admin");
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix + "-worker");
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix);

        List<Long> typeIds = new ArrayList<>();
        List<Long> vehicleIds = new ArrayList<>();
        List<String> serials = new ArrayList<>();
        int index = 0;
        for (String typeName : typeNames) {
            long typeId = jdbc.queryForObject("""
                    insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                    values (?, 500, 60, 48, ?) returning id
                    """, Long.class, suffix + " " + typeName + " " + index++, municipalityId);
            String serial = "MT-RULE-" + UUID.randomUUID();
            long vehicleId = jdbc.queryForObject("""
                    insert into vehicle (
                        unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                        pending_maintenance, battery_percent, municipality_id
                    ) values (?, ?, ?, 'AVAILABLE', true, false, false, 80.0, ?) returning id
                    """, Long.class, serial, typeId, hubId, municipalityId);
            typeIds.add(typeId);
            vehicleIds.add(vehicleId);
            serials.add(serial);
        }
        return new Fixture(municipalityId, teamId, administratorId, workerId, hubId,
                typeIds, vehicleIds, serials, suffix);
    }

    private MockHttpSession adminSession(Fixture fixture) {
        return session(AppUserRole.MUNICIPAL_ADMINISTRATOR, fixture, fixture.administratorId());
    }

    private MockHttpSession workerSession(Fixture fixture) {
        return session(AppUserRole.FIELD_WORKER, fixture, fixture.workerId());
    }

    private MockHttpSession session(AppUserRole role, Fixture fixture, long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, fixture.teamId());
        return session;
    }

    private record Fixture(
            long municipalityId,
            long teamId,
            long administratorId,
            long workerId,
            long hubId,
            List<Long> vehicleTypeIds,
            List<Long> vehicleIds,
            List<String> serials,
            String municipalityName) {
    }
}
