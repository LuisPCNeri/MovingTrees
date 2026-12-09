package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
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
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DisplayName("Hub registration integration tests")
class HubsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("Registers a hub in the caller's municipality and returns created data")
    @Requirement("MT-33")
    void registersHubInCallersMunicipality() throws Exception {
        long municipalityId = municipality(jdbc, "hub-register-caller");
        long otherMunicipalityId = municipality(jdbc, "hub-register-other");

        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("Central Hub"))
                .andExpect(jsonPath("$.latitude").value(38.7223))
                .andExpect(jsonPath("$.longitude").value(-9.1393))
                .andExpect(jsonPath("$.greenSpace").value(true))
                .andExpect(jsonPath("$.municipality").value("hub-register-caller"))
                .andExpect(jsonPath("$.occupancy").value(0));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from hub where name = 'Central Hub' and municipality_id = ?
                """, Integer.class, municipalityId));
        assertEquals(0, jdbc.queryForObject("""
                select count(*) from hub where name = 'Central Hub' and municipality_id = ?
                """, Integer.class, otherMunicipalityId));
    }

    @Test
    @DisplayName("Makes a newly registered hub visible in the caller's hub list")
    @Requirement("MT-33")
    void newlyRegisteredHubAppearsInHubList() throws Exception {
        long municipalityId = municipality(jdbc, "hub-register-then-list");

        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/hubs").session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Central Hub"))
                .andExpect(jsonPath("$[0].occupancy").value(0));
    }

    @Test
    @DisplayName("Returns bad request for missing or invalid hub fields")
    @Requirement("MT-33")
    void rejectsMissingAndInvalidHubFields() throws Exception {
        long municipalityId = municipality(jdbc, "hub-register-invalid");
        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.name").exists())
                .andExpect(jsonPath("$.fieldErrors.latitude").exists())
                .andExpect(jsonPath("$.fieldErrors.longitude").exists())
                .andExpect(jsonPath("$.fieldErrors.greenSpace").exists());
        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"North","latitude":90.1,"longitude":0,"greenSpace":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.latitude").exists());
        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"East","latitude":0,"longitude":180.1,"greenSpace":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.longitude").exists());
    }

    @Test
    @DisplayName("Returns forbidden when the caller is not a fleet operator")
    void rejectsUnauthorizedCaller() throws Exception {
        long municipalityId = municipality(jdbc, "hub-register-unauthorized");
        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.MUNICIPAL_ADMINISTRATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Allows active field worker to list hubs but keeps write methods forbidden")
    @Requirement("MT-35")
    void fieldWorkerCanListHubsButCannotWrite() throws Exception {
        long municipalityA = municipality(jdbc, "hub-list-fw-a");
        long municipalityB = municipality(jdbc, "hub-list-fw-b");
        long teamId = pt.ua.MovingTree.support.IdentityTestData.team(jdbc, municipalityA, "hub-fw-team");
        long workerId = pt.ua.MovingTree.support.IdentityTestData.user(
                jdbc, municipalityA, teamId, "Paulo", "paulo-hub", "FIELD_WORKER", "ACTIVE");
        long hubA = insertHub(municipalityA, "A hub");
        insertHub(municipalityB, "B hub");
        long vehicleTypeId = insertVehicleType(municipalityA, "hub-fw-type");
        insertVehicle("HUB-FW-VEH", vehicleTypeId, hubA, municipalityA);

        MockHttpSession workerSession = session(AppUserRole.FIELD_WORKER, municipalityA);
        workerSession.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, workerId);

        mockMvc.perform(get("/hubs").session(workerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("A hub"))
                .andExpect(jsonPath("$[0].occupancy").value(1));

        mockMvc.perform(post("/hubs")
                        .session(workerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/hubs/{id}", hubA)
                        .session(workerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects field worker hub list without user identity")
    void rejectsFieldWorkerHubListWithoutUserIdentity() throws Exception {
        long municipalityId = municipality(jdbc, "hub-list-fw-no-user");
        mockMvc.perform(get("/hubs").session(session(AppUserRole.FIELD_WORKER, municipalityId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Returns conflict when a hub name already exists in the caller's municipality")
    @Requirement("MT-33")
    void rejectsDuplicateNameInMunicipality() throws Exception {
        long municipalityId = municipality(jdbc, "hub-register-duplicate");
        jdbc.update("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, 'Central Hub', 0, 0)
                """, municipalityId);

        mockMvc.perform(post("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.name").exists());
    }

    @Test
    @DisplayName("Lists only caller municipality hubs with vehicle occupancy")
    @Requirement({"MT-33", "MT-34"})
    void listsOnlyCallersHubsWithOccupancy() throws Exception {
        long municipalityA = municipality(jdbc, "hub-list-a");
        long municipalityB = municipality(jdbc, "hub-list-b");
        long hubA = insertHub(municipalityA, "Caller hub");
        insertHub(municipalityB, "Foreign hub");
        long vehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('hub-list-type-a', 500, 120, 80, ?) returning id
                """, Long.class, municipalityA);
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('HUB-LIST-VEHICLE', ?, ?, 'AVAILABLE', ?)
                """, vehicleTypeId, hubA, municipalityA);

        mockMvc.perform(get("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Caller hub"))
                .andExpect(jsonPath("$[0].municipality").value("hub-list-a"))
                .andExpect(jsonPath("$[0].occupancy").value(1));
    }

    @Test
    @DisplayName("Returns an empty hub array when the caller's municipality has no hubs")
    void returnsEmptyHubArrayWhenNoneExist() throws Exception {
        long municipalityId = municipality(jdbc, "hub-list-empty");
        mockMvc.perform(get("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @DisplayName("Returns hub occupancy overview with configured range and active alert")
    @Requirement("MT-34")
    void returnsHubOccupancyOverviewWithActiveAlert() throws Exception {
        long municipalityId = municipality(jdbc, "hub-overview-owner");
        long hubId = insertHub(municipalityId, "Overview hub", 2, 5);
        long vehicleTypeId = insertVehicleType(municipalityId, "hub-overview-type");
        insertVehicle("HUB-OVERVIEW-VEHICLE", vehicleTypeId, hubId, municipalityId);
        insertActiveAlert(hubId, "MINIMUM");

        mockMvc.perform(get("/hubs/overview")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(hubId))
                .andExpect(jsonPath("$[0].name").value("Overview hub"))
                .andExpect(jsonPath("$[0].municipality").value("hub-overview-owner"))
                .andExpect(jsonPath("$[0].occupancy").value(1))
                .andExpect(jsonPath("$[0].minOccupancy").value(2))
                .andExpect(jsonPath("$[0].maxOccupancy").value(5))
                .andExpect(jsonPath("$[0].activeAlert.limitType").value("MINIMUM"))
                .andExpect(jsonPath("$[0].activeAlert.raisedAt").exists());
    }

    @Test
    @DisplayName("Returns forbidden when a non-fleet-operator requests the hub overview")
    void rejectsUnauthorizedHubOccupancyOverview() throws Exception {
        long municipalityId = municipality(jdbc, "hub-overview-unauthorized");
        mockMvc.perform(get("/hubs/overview")
                        .session(session(AppUserRole.MUNICIPAL_ADMINISTRATOR, municipalityId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Overview uses each hub's own configured limits and active alert")
    @Requirement("MT-34")
    void overviewUsesEachHubsConfiguredLimitsAndActiveAlert() throws Exception {
        long municipalityA = municipality(jdbc, "hub-overview-limits-a");
        long municipalityB = municipality(jdbc, "hub-overview-limits-b");
        long hubA = insertHub(municipalityA, "Hub A", 2, 5);
        long hubB = insertHub(municipalityB, "Hub B", 0, 1);
        long vehicleTypeA = insertVehicleType(municipalityA, "hub-overview-limits-type-a");
        long vehicleTypeB = insertVehicleType(municipalityB, "hub-overview-limits-type-b");
        insertVehicle("HUB-OVERVIEW-LIMITS-A1", vehicleTypeA, hubA, municipalityA);
        insertVehicle("HUB-OVERVIEW-LIMITS-B1", vehicleTypeB, hubB, municipalityB);
        insertVehicle("HUB-OVERVIEW-LIMITS-B2", vehicleTypeB, hubB, municipalityB);
        insertActiveAlert(hubA, "MINIMUM");
        insertActiveAlert(hubB, "MAXIMUM");

        mockMvc.perform(get("/hubs/overview")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(hubA))
                .andExpect(jsonPath("$[0].occupancy").value(1))
                .andExpect(jsonPath("$[0].minOccupancy").value(2))
                .andExpect(jsonPath("$[0].maxOccupancy").value(5))
                .andExpect(jsonPath("$[0].activeAlert.limitType").value("MINIMUM"));

        mockMvc.perform(get("/hubs/overview")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(hubB))
                .andExpect(jsonPath("$[0].occupancy").value(2))
                .andExpect(jsonPath("$[0].minOccupancy").value(0))
                .andExpect(jsonPath("$[0].maxOccupancy").value(1))
                .andExpect(jsonPath("$[0].activeAlert.limitType").value("MAXIMUM"));
    }

    @Test
    @DisplayName("Hub occupancy endpoints exclude soft-deleted vehicles")
    @Requirement("MT-34")
    void hubOccupancyEndpointsExcludeSoftDeletedVehicles() throws Exception {
        long municipalityId = municipality(jdbc, "hub-occupancy-deleted");
        long deletedOnlyHub = insertHub(municipalityId, "Deleted only hub", 0, 5);
        long mixedHub = insertHub(municipalityId, "Mixed hub", 0, 5);
        long vehicleTypeId = insertVehicleType(municipalityId, "hub-occupancy-deleted-type");
        insertVehicle("HUB-OCCUPANCY-ACTIVE", vehicleTypeId, mixedHub, municipalityId);
        insertVehicle("HUB-OCCUPANCY-DELETED", vehicleTypeId, mixedHub, municipalityId);
        insertVehicle("HUB-OCCUPANCY-DELETED-ONLY", vehicleTypeId, deletedOnlyHub, municipalityId);
        jdbc.update("""
                update vehicle set deleted = true
                where unique_serial in ('HUB-OCCUPANCY-DELETED', 'HUB-OCCUPANCY-DELETED-ONLY')
                """);

        mockMvc.perform(get("/hubs/overview")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Deleted only hub"))
                .andExpect(jsonPath("$[0].occupancy").value(0))
                .andExpect(jsonPath("$[1].name").value("Mixed hub"))
                .andExpect(jsonPath("$[1].occupancy").value(1));

        mockMvc.perform(get("/hubs")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Deleted only hub"))
                .andExpect(jsonPath("$[0].occupancy").value(0))
                .andExpect(jsonPath("$[1].name").value("Mixed hub"))
                .andExpect(jsonPath("$[1].occupancy").value(1));
    }

    @Test
    @DisplayName("Returns a hub with its assigned vehicles and occupancy")
    @Requirement({"MT-33", "MT-34"})
    void returnsHubDetailsWithVehicles() throws Exception {
        long municipalityId = municipality(jdbc, "hub-details-owner");
        long hubId = insertHub(municipalityId, "Detail hub");
        long vehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('hub-details-type', 500, 120, 80, ?) returning id
                """, Long.class, municipalityId);
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('HUB-DETAIL-VEHICLE', ?, ?, 'AVAILABLE', ?)
                """, vehicleTypeId, hubId, municipalityId);

        mockMvc.perform(get("/hubs/{id}", hubId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(hubId))
                .andExpect(jsonPath("$.name").value("Detail hub"))
                .andExpect(jsonPath("$.municipality").value("hub-details-owner"))
                .andExpect(jsonPath("$.occupancy").value(1))
                .andExpect(jsonPath("$.vehicles.length()").value(1))
                .andExpect(jsonPath("$.vehicles[0].uniqueSerial").value("HUB-DETAIL-VEHICLE"));
    }

    @Test
    @DisplayName("Returns not found for a missing or foreign municipality hub")
    void returnsNotFoundForMissingOrForeignHub() throws Exception {
        long municipalityA = municipality(jdbc, "hub-details-a");
        long municipalityB = municipality(jdbc, "hub-details-b");
        long foreignHubId = insertHub(municipalityB, "Foreign detail hub");

        mockMvc.perform(get("/hubs/{id}", 999999L)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/hubs/{id}", foreignHubId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Updates hub fields while preserving assigned vehicle links")
    @Requirement("MT-33")
    void updatesHubAndPreservesAssignedVehicles() throws Exception {
        long municipalityId = municipality(jdbc, "hub-update-owner");
        long hubId = insertHub(municipalityId, "Before update");
        long vehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('hub-update-type', 500, 120, 80, ?) returning id
                """, Long.class, municipalityId);
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('HUB-UPDATE-VEHICLE', ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, vehicleTypeId, hubId, municipalityId);

        mockMvc.perform(put("/hubs/{id}", hubId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"After update","latitude":38.7,"longitude":-9.1,"greenSpace":false}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("After update"))
                .andExpect(jsonPath("$.greenSpace").value(false));

        entityManager.flush();
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle where id = ? and hub_id = ?
                """, Integer.class, vehicleId, hubId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from hub where id = ? and municipality_id = ?
                  and name = 'After update' and green_space = false
                """, Integer.class, hubId, municipalityId));
        assertEquals(38.7, jdbc.queryForObject(
                "select latitude from hub where id = ?", Double.class, hubId), 0.00001);
        assertEquals(-9.1, jdbc.queryForObject(
                "select longitude from hub where id = ?", Double.class, hubId), 0.00001);
    }

    @Test
    @DisplayName("Returns bad request, not found, and conflict for invalid hub updates")
    @Requirement("MT-33")
    void rejectsInvalidMissingAndDuplicateUpdates() throws Exception {
        long municipalityId = municipality(jdbc, "hub-update-validation");
        long hubId = insertHub(municipalityId, "Existing hub");
        insertHub(municipalityId, "Taken hub");

        mockMvc.perform(put("/hubs/{id}", hubId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Invalid coordinates","latitude":-90.1,"longitude":0,"greenSpace":true}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.latitude").exists());
        mockMvc.perform(put("/hubs/{id}", 999999L)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/hubs/{id}", hubId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Taken hub","latitude":0,"longitude":0,"greenSpace":true}
                                """))
                .andExpect(status().isConflict());
    }

    private String validRequest() {
        return """
                {"name":"Central Hub","latitude":38.7223,"longitude":-9.1393,"greenSpace":true}
                """;
    }

    private long insertHub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude, green_space)
                values (?, ?, 0, 0, true) returning id
                """, Long.class, municipalityId, name);
    }

    private long insertHub(
            long municipalityId, String name, Integer minOccupancy, Integer maxOccupancy) {
        return jdbc.queryForObject("""
                insert into hub
                    (municipality_id, name, latitude, longitude, green_space, min_occupancy, max_occupancy)
                values (?, ?, 0, 0, true, ?, ?) returning id
                """, Long.class, municipalityId, name, minOccupancy, maxOccupancy);
    }

    private long insertVehicleType(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, name, municipalityId);
    }

    private void insertVehicle(String serial, long vehicleTypeId, long hubId, long municipalityId) {
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?)
                """, serial, vehicleTypeId, hubId, municipalityId);
    }

    private void insertActiveAlert(long hubId, String limitType) {
        jdbc.update("""
                insert into occupancy_alert (hub_id, limit_type, raised_at)
                values (?, ?, now())
                """, hubId, limitType);
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
