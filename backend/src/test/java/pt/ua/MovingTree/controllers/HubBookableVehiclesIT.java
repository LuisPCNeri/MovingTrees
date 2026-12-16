package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
@DisplayName("Hub bookable vehicles integration tests")
class HubBookableVehiclesIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Browses available vehicles at Parque Central on SC-07 dataset with optional type filter and team restrictions")
    @Requirement("MT-35")
    void browsesAvailableVehiclesOnSc07Dataset() throws Exception {
        long municipalityId = municipality(jdbc, "sc07-browse-muni");
        long teamId = team(jdbc, municipalityId, "sc07-team");
        long workerId = user(
                jdbc, municipalityId, teamId, "Paulo", "sc07-paulo", "FIELD_WORKER", "ACTIVE");

        long parqueCentralId = hub(municipalityId, "Parque Central");
        long estacaoSulId = hub(municipalityId, "Estação Sul");
        long emptyHubId = hub(municipalityId, "Empty Hub");

        long eBikeTypeId = vehicleType(municipalityId, "SC07 Browse E-Bike", 500, 15, 40);
        long cargoBikeTypeId = vehicleType(municipalityId, "SC07 Browse Cargo Bike", 750, 60, 48);
        long tricycleTypeId = vehicleType(municipalityId, "SC07 Browse Tricycle", 900, 80, 35);
        long restrictedTypeId = vehicleType(municipalityId, "SC07 Restricted Utility", 800, 70, 50);

        jdbc.update("""
                insert into team_vehicle_type_restriction (municipality_id, team_id, vehicle_type_id)
                values (?, ?, ?)
                """, municipalityId, teamId, restrictedTypeId);

        vehicle("EB-80", eBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 80.0, false);
        vehicle("CB-60", cargoBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 60.0, false);
        vehicle("TR-MAINT", tricycleTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 90.0, true);
        vehicle("EB-18", eBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 18.0, false);
        vehicle("CB-DEACT", cargoBikeTypeId, parqueCentralId, municipalityId, "AVAILABLE", false, false, 95.0, false);
        vehicle("UT-REST", restrictedTypeId, parqueCentralId, municipalityId, "AVAILABLE", true, false, 95.0, false);
        vehicle("CB-SUL", cargoBikeTypeId, estacaoSulId, municipalityId, "AVAILABLE", true, false, 85.0, false);

        MockHttpSession session = session(AppUserRole.FIELD_WORKER, municipalityId, workerId);

        mockMvc.perform(get("/hubs/{hubId}/vehicles", parqueCentralId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].uniqueSerial").value("CB-60"))
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$[0].available").value(true))
                .andExpect(jsonPath("$[0].batteryPercent").value(60.0))
                .andExpect(jsonPath("$[0].hub.id").value(parqueCentralId))
                .andExpect(jsonPath("$[0].hub.name").value("Parque Central"))
                .andExpect(jsonPath("$[0].type.id").value(cargoBikeTypeId))
                .andExpect(jsonPath("$[0].type.maxLoad").value(60))
                .andExpect(jsonPath("$[0].type.autonomy").value(48))
                .andExpect(jsonPath("$[1].uniqueSerial").value("EB-80"))
                .andExpect(jsonPath("$[1].batteryPercent").value(80.0));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", parqueCentralId)
                        .param("typeId", String.valueOf(cargoBikeTypeId))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value("CB-60"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", parqueCentralId)
                        .param("typeId", String.valueOf(restrictedTypeId))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", emptyHubId).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("Filters by minLoad and minAutonomy together (AND) including boundary and below-limit cases")
    @Requirement("MT-35")
    void filtersByLoadAndAutonomyWithBoundaryValues() throws Exception {
        long municipalityId = municipality(jdbc, "sc07-load-autonomy-muni");
        long teamId = team(jdbc, municipalityId, "sc07-load-autonomy-team");
        long workerId = user(
                jdbc, municipalityId, teamId, "Paulo LA", "sc07-paulo-la", "FIELD_WORKER", "ACTIVE");

        long hubId = hub(municipalityId, "Parque Central LA");
        long eBikeTypeId = vehicleType(municipalityId, "SC07 LA E-Bike", 500, 15, 40);
        long cargoBikeTypeId = vehicleType(municipalityId, "SC07 LA Cargo Bike", 750, 60, 48);
        long tricycleTypeId = vehicleType(municipalityId, "SC07 LA Tricycle", 900, 80, 25);

        vehicle("EB-80-LA", eBikeTypeId, hubId, municipalityId, "AVAILABLE", true, false, 80.0, false);
        vehicle("CB-60-LA", cargoBikeTypeId, hubId, municipalityId, "AVAILABLE", true, false, 60.0, false);
        vehicle("TR-90-LA", tricycleTypeId, hubId, municipalityId, "AVAILABLE", true, false, 90.0, false);

        MockHttpSession session = session(AppUserRole.FIELD_WORKER, municipalityId, workerId);

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minLoad", "50")
                        .param("minAutonomy", "30")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value("CB-60-LA"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minLoad", "60")
                        .param("minAutonomy", "48")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].uniqueSerial").value("CB-60-LA"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minLoad", "61")
                        .param("minAutonomy", "48")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minLoad", "60")
                        .param("minAutonomy", "49")
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minLoad", "-1")
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.minLoad").exists());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minAutonomy", "-1")
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.minAutonomy").exists());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minLoad", "abc")
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));

        mockMvc.perform(get("/hubs/{hubId}/vehicles", hubId)
                        .param("minAutonomy", "1.5")
                        .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid request parameter"));
    }

    @Test
    @DisplayName("Rejects foreign hub, unknown type, and unauthorized or inactive callers")
    void rejectsForeignHubUnknownTypeAndUnauthorizedCallers() throws Exception {
        long municipalityId = municipality(jdbc, "sc07-browse-errors-muni");
        long otherMunicipalityId = municipality(jdbc, "sc07-browse-errors-other");
        long teamId = team(jdbc, municipalityId, "sc07-errors-team");
        long activeWorkerId = user(
                jdbc, municipalityId, teamId, "Active Worker", "sc07-active", "FIELD_WORKER", "ACTIVE");
        long inactiveWorkerId = user(
                jdbc, municipalityId, teamId, "Inactive Worker", "sc07-inactive", "FIELD_WORKER", "INACTIVE");
        long operatorId = user(
                jdbc, municipalityId, teamId, "Operator", "sc07-operator", "FLEET_OPERATOR", "ACTIVE");

        long localHubId = hub(municipalityId, "Local Hub");
        long foreignHubId = hub(otherMunicipalityId, "Foreign Hub");
        long foreignTypeId = vehicleType(otherMunicipalityId, "Foreign Type", 500, 30, 40);

        MockHttpSession workerSession = session(AppUserRole.FIELD_WORKER, municipalityId, activeWorkerId);

        mockMvc.perform(get("/hubs/{hubId}/vehicles", foreignHubId).session(workerSession))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", 999999L).session(workerSession))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", localHubId)
                        .param("typeId", String.valueOf(foreignTypeId))
                        .session(workerSession))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.typeId").exists());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", localHubId))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", localHubId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId, operatorId)))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/hubs/{hubId}/vehicles", localHubId)
                        .session(session(AppUserRole.FIELD_WORKER, municipalityId, inactiveWorkerId)))
                .andExpect(status().isForbidden());
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long vehicleType(
            long municipalityId, String name, int batteryCapacity, int maxLoad, int autonomy) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, name, batteryCapacity, maxLoad, autonomy, municipalityId);
    }

    private void vehicle(
            String serial,
            long typeId,
            long hubId,
            long municipalityId,
            String status,
            boolean active,
            boolean deleted,
            Double batteryPercent,
            boolean pendingMaintenance) {
        jdbc.update("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    municipality_id, battery_percent, pending_maintenance
                )
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, serial, typeId, hubId, status, active, deleted, municipalityId, batteryPercent, pendingMaintenance);
    }

    private MockHttpSession session(AppUserRole role, long municipalityId, long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        return session;
    }
}
