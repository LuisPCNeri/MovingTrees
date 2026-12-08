package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;
import static pt.ua.MovingTree.support.IdentityTestData.team;
import static pt.ua.MovingTree.support.IdentityTestData.user;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DisplayName("Vehicle recommendation integration tests")
class RecommendationsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("SC-08 ranks MT-CB-01 first for 50 kg over 12 km and hides restricted types")
    @Requirement("MT-36")
    void ranksMtCb01FirstOnSc08() throws Exception {
        Scenario scenario = scenario();

        mockMvc.perform(post("/recommendations")
                        .session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":%d,"loadKg":50,"distanceKm":12}
                                """.formatted(scenario.hubId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hubId").value(scenario.hubId()))
                .andExpect(jsonPath("$.requiredLoadKg").value(50))
                .andExpect(jsonPath("$.requiredDistanceKm").value(12))
                .andExpect(jsonPath("$.vehicles.length()").value(2))
                .andExpect(jsonPath("$.vehicles[0].uniqueSerial").value("MT-CB-01"))
                .andExpect(jsonPath("$.vehicles[0].type").value("SC08 Cargo Bike"))
                .andExpect(jsonPath("$.vehicles[0].maxLoadKg").value(60))
                .andExpect(jsonPath("$.vehicles[0].autonomyKm").value(48))
                .andExpect(jsonPath("$.vehicles[0].batteryPercent").value(60.0))
                .andExpect(jsonPath("$.vehicles[1].uniqueSerial").value("SC08-TR-01"))
                .andExpect(jsonPath("$.unmet.length()").value(0));
    }

    @Test
    @DisplayName("SC-08 names the load requirement when no available vehicle can carry 120 kg")
    @Requirement("MT-36")
    void reportsUnmetLoadOnSc08() throws Exception {
        Scenario scenario = scenario();

        mockMvc.perform(post("/recommendations")
                        .session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":%d,"loadKg":120,"distanceKm":12}
                                """.formatted(scenario.hubId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles.length()").value(0))
                .andExpect(jsonPath("$.unmet.length()").value(1))
                .andExpect(jsonPath("$.unmet[0]").value("loadKg"))
                .andExpect(jsonPath("$.message").value("No available vehicle can carry 120 kg."));
    }

    @Test
    @DisplayName("Rejects non-field-worker callers and hubs outside the caller's municipality")
    @Requirement("MT-36")
    void rejectsUnauthorizedCallersAndForeignHubs() throws Exception {
        Scenario scenario = scenario();
        long operatorId = user(
                jdbc, scenario.municipalityId(), scenario.teamId(),
                "SC08 Operator", "sc08-operator", "FLEET_OPERATOR", "ACTIVE");
        long foreignMunicipalityId = municipality(jdbc, "SC08 Foreign Municipality");
        long foreignHubId = hub(foreignMunicipalityId, "SC08 Foreign Hub");

        mockMvc.perform(post("/recommendations")
                        .session(session(
                                AppUserRole.FLEET_OPERATOR, scenario.municipalityId(), operatorId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":%d,"loadKg":50,"distanceKm":12}
                                """.formatted(scenario.hubId())))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/recommendations")
                        .session(scenario.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"hubId":%d,"loadKg":50,"distanceKm":12}
                                """.formatted(foreignHubId)))
                .andExpect(status().isNotFound());
    }

    private Scenario scenario() {
        Long municipalityId = jdbc.queryForObject(
                "select id from municipality where name = 'demo-municipality'", Long.class);
        long teamId = team(jdbc, municipalityId, "SC08 Green Maintenance");
        long workerId = user(
                jdbc, municipalityId, teamId, "Paulo SC08", "sc08-paulo", "FIELD_WORKER", "ACTIVE");
        long hubId = hub(municipalityId, "SC08 Parque Central");

        long cargoTypeId = vehicleType(municipalityId, "SC08 Cargo Bike", 750, 60, 48);
        long eBikeTypeId = vehicleType(municipalityId, "SC08 E-Bike", 500, 15, 40);
        long tricycleTypeId = vehicleType(municipalityId, "SC08 Tricycle", 900, 80, 35);
        long restrictedTypeId = vehicleType(municipalityId, "SC08 Restricted Utility", 800, 70, 50);

        jdbc.update("""
                update vehicle
                set vehicle_type_id = ?, hub_id = ?, status = 'AVAILABLE', active = true,
                    deleted = false, battery_percent = 60.0, pending_maintenance = false
                where unique_serial = 'MT-CB-01'
                """, cargoTypeId, hubId);

        vehicle("SC08-EB-01", eBikeTypeId, hubId, municipalityId, 80.0);
        vehicle("SC08-TR-01", tricycleTypeId, hubId, municipalityId, 90.0);
        vehicle("SC08-UT-01", restrictedTypeId, hubId, municipalityId, 95.0);

        jdbc.update("""
                insert into team_vehicle_type_restriction (municipality_id, team_id, vehicle_type_id)
                values (?, ?, ?)
                """, municipalityId, teamId, restrictedTypeId);

        return new Scenario(
                municipalityId,
                hubId,
                teamId,
                session(AppUserRole.FIELD_WORKER, municipalityId, workerId));
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude, green_space)
                values (?, ?, 0, 0, true) returning id
                """, Long.class, municipalityId, name);
    }

    private long vehicleType(
            long municipalityId, String name, int batteryCapacity, int maxLoad, int autonomy) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, name, batteryCapacity, maxLoad, autonomy, municipalityId);
    }

    private void vehicle(String serial, long typeId, long hubId, long municipalityId, double batteryPercent) {
        jdbc.update("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    municipality_id, battery_percent, pending_maintenance
                )
                values (?, ?, ?, 'AVAILABLE', true, false, ?, ?, false)
                """, serial, typeId, hubId, municipalityId, batteryPercent);
    }

    private MockHttpSession session(AppUserRole role, long municipalityId, long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        return session;
    }

    private record Scenario(
            long municipalityId, long hubId, long teamId, MockHttpSession session) {
    }
}
