package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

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
@DisplayName("Hub registration integration tests")
class HubsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Registers a hub in the caller's municipality and returns created data")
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
    @DisplayName("Returns bad request for missing or invalid hub fields")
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
    @DisplayName("Returns conflict when a hub name already exists in the caller's municipality")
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

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
