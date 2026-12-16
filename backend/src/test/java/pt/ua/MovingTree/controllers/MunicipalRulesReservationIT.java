package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hamcrest.Matchers;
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
@DisplayName("Municipal rules reservation integration tests")
class MunicipalRulesReservationIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BatteryTelemetryStore batteryStore;

    @Test
    @DisplayName("Rejects a 3 hour reservation when the maximum is 2 hours and names the rule")
    @Requirement("MT-50")
    void rejectsReservationAboveConfiguredMaximum() throws Exception {
        Fixture fixture = fixture("rules-max-duration", List.of("Cargo Bike"));
        updateRules(fixture, 120, "0.00", "[]");
        setBattery(fixture);

        mockMvc.perform(post("/reservations/immediate")
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleIds().getFirst()
                                + ",\"durationMinutes\":180}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason",
                        Matchers.allOf(Matchers.containsString("Maximum duration"),
                                Matchers.containsString("120 minutes"))));
    }

    @Test
    @DisplayName("Rejects a Utility Tricycle restricted to the Waste team for a non-Waste team")
    @Requirement("MT-50")
    void rejectsTeamRestrictedVehicleType() throws Exception {
        Fixture fixture = fixture("rules-restricted-type", List.of("Utility Tricycle"));
        jdbc.update("update team set name = 'Green Maintenance' where id = ?", fixture.teamId());
        String restrictions = """
                [{"teamId":%d,"vehicleTypeIds":[%d]}]
                """.formatted(fixture.teamId(), fixture.vehicleTypeIds().getFirst());
        updateRules(fixture, 120, "0.00", restrictions);
        setBattery(fixture);

        mockMvc.perform(post("/reservations/immediate")
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleIds().getFirst()
                                + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason",
                        Matchers.containsString("Team vehicle type rule violated")));
    }

    @Test
    @DisplayName("Rejects a reservation below the configured municipal minimum battery")
    void rejectsVehicleBelowConfiguredMinimumBattery() throws Exception {
        Fixture fixture = fixture("rules-minimum-battery", List.of("Cargo Bike"));
        updateRules(fixture, 120, "0.00", "[]");
        batteryStore.update(fixture.municipalityName(), fixture.serials().getFirst(), 20.0, Instant.now());
        mockMvc.perform(put("/municipalities/me/rules").session(adminSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxTripDurationMinutes": 120,
                                  "minimumBatteryPercent": 40,
                                  "pickupWindowMinutes": 15,
                                  "hubMinimumOccupancy": 0,
                                  "hubMaximumOccupancy": 10,
                                  "depositAmount": 0,
                                  "overtimeRatePerMinute": 0,
                                  "availabilityTargetPercent": 90,
                                  "restrictedVehicleTypes": []
                                }
                                """))
                .andExpect(status().isOk());

        mockMvc.perform(post("/reservations/immediate")
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleIds().getFirst()
                                + ",\"durationMinutes\":30}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.fieldErrors.reason",
                        Matchers.containsString("Minimum battery rule violated")));
    }

    @Test
    @DisplayName("Uses the new deposit for new reservations and retains earlier transaction amounts")
    @Requirement("MT-50")
    void preservesDepositAmountPerReservationVersion() throws Exception {
        Fixture fixture = fixture("rules-deposit-history", List.of("Cargo Bike", "E-Bike"));
        updateRules(fixture, 120, "10.00", "[]");
        setBattery(fixture);

        long firstReservation = createImmediateReservation(fixture, fixture.vehicleIds().get(0));
        updateRules(fixture, 120, "15.00", "[]");
        long secondReservation = createImmediateReservation(fixture, fixture.vehicleIds().get(1));

        assertEquals(new BigDecimal("10.00"), jdbc.queryForObject("""
                select amount from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_HOLD'
                """, BigDecimal.class, firstReservation));
        assertEquals(new BigDecimal("15.00"), jdbc.queryForObject("""
                select amount from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_HOLD'
                """, BigDecimal.class, secondReservation));
        assertEquals(new BigDecimal("10.00"), jdbc.queryForObject(
                "select deposit_charge from reservation where id = ?", BigDecimal.class, firstReservation));
        assertEquals(new BigDecimal("15.00"), jdbc.queryForObject(
                "select deposit_charge from reservation where id = ?", BigDecimal.class, secondReservation));
        assertEquals(2, jdbc.queryForObject("""
                select count(distinct rule_version_id) from reservation where id in (?, ?)
                """, Integer.class, firstReservation, secondReservation));
    }

    @Test
    @DisplayName("Calculates trip overtime from the municipal rules captured by its reservation")
    @Requirement("MT-50")
    void usesReservationRulesForTripOvertime() throws Exception {
        Fixture fixture = fixture("rules-overtime-snapshot", List.of("Cargo Bike"));
        updateRules(fixture, 1, "10.00", "[]", "0.25");
        setBattery(fixture);
        long reservationId = createImmediateReservation(fixture, fixture.vehicleIds().getFirst(), 1);

        String startedResponse = mockMvc.perform(post("/trips")
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number tripId = com.jayway.jsonpath.JsonPath.read(startedResponse, "$.id");
        jdbc.update("update trip set started_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(120)), tripId.longValue());

        updateRules(fixture, 3, "10.00", "[]", "1.00");
        mockMvc.perform(post("/trips/{id}/end", tripId.longValue())
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.hubId() + "}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/trips/{id}/charges", tripId.longValue()).session(workerSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overtime").value(0.25));
        assertEquals(new BigDecimal("0.25"), jdbc.queryForObject(
                "select overtime_charge from reservation where id = ?", BigDecimal.class, reservationId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where trip_id = ? and entry_type = 'OVERTIME_CHARGE' and amount = 0.25
                  and rule_version_id = (
                    select rule_version_id from reservation where id = ?
                  )
                """, Integer.class, tripId.longValue(), reservationId));
    }

    private long createImmediateReservation(Fixture fixture, long vehicleId) throws Exception {
        return createImmediateReservation(fixture, vehicleId, 30);
    }

    private long createImmediateReservation(Fixture fixture, long vehicleId, int durationMinutes) throws Exception {
        String response = mockMvc.perform(post("/reservations/immediate")
                        .session(workerSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + vehicleId + ",\"durationMinutes\":"
                                + durationMinutes + "}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number reservationId = com.jayway.jsonpath.JsonPath.read(response, "$.id");
        return reservationId.longValue();
    }

    private void updateRules(Fixture fixture, int maxDuration, String deposit, String restrictions) throws Exception {
        updateRules(fixture, maxDuration, deposit, restrictions, "0.50");
    }

    private void updateRules(
            Fixture fixture, int maxDuration, String deposit, String restrictions, String overtimeRate)
            throws Exception {
        mockMvc.perform(put("/municipalities/me/rules").session(adminSession(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "maxTripDurationMinutes": %d,
                                  "minimumBatteryPercent": 25,
                                  "pickupWindowMinutes": 15,
                                  "hubMinimumOccupancy": 0,
                                  "hubMaximumOccupancy": 10,
                                  "depositAmount": %s,
                                  "overtimeRatePerMinute": %s,
                                  "availabilityTargetPercent": 90,
                                  "restrictedVehicleTypes": %s
                                }
                                """.formatted(maxDuration, deposit, overtimeRate, restrictions)))
                .andExpect(status().isOk());
    }

    private void setBattery(Fixture fixture) {
        for (String serial : fixture.serials()) {
            batteryStore.update(fixture.municipalityName(), serial, 80.0, Instant.now());
        }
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
        for (int index = 0; index < typeNames.size(); index++) {
            long typeId = jdbc.queryForObject("""
                    insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                    values (?, 500, 100, 50, ?) returning id
                    """, Long.class, suffix + " " + typeNames.get(index), municipalityId);
            String serial = "MT-RULE-" + UUID.randomUUID();
            long vehicleId = jdbc.queryForObject("""
                    insert into vehicle (
                        unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                        pending_maintenance, municipality_id
                    ) values (?, ?, ?, 'AVAILABLE', true, false, false, ?) returning id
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
