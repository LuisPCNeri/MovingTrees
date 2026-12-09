package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.Set;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.domain.VehicleActivationBlocker;
import pt.ua.MovingTree.entities.Vehicle;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.VehicleActivationBlockerChecker;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VehicleActivationControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;
    @MockitoBean
    private VehicleActivationBlockerChecker activationBlockerChecker;

    @Test
    @DisplayName("Deactivates and reactivates a vehicle without changing its lifecycle status")
    @Requirement("MT-32")
    void deactivatesAndReactivatesVehicleWithoutChangingLifecycleStatus() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-activation-toggle");
        long typeId = vehicleType(municipalityId, "activation-toggle-type");
        long hubId = hub(municipalityId, "activation-toggle-hub");
        long vehicleId = vehicle("VH-ACTIVATION-TOGGLE", typeId, hubId, municipalityId, "AVAILABLE", true);
        when(activationBlockerChecker.findBlockers(any(Vehicle.class))).thenReturn(Set.of());

        mockMvc.perform(patch("/vehicles/{id}/activation", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
        entityManager.flush();
        assertEquals(false, jdbc.queryForObject("select active from vehicle where id = ?", Boolean.class, vehicleId));
        assertEquals("AVAILABLE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, vehicleId));

        mockMvc.perform(patch("/vehicles/{id}/activation", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
        entityManager.flush();
        assertEquals(true, jdbc.queryForObject("select active from vehicle where id = ?", Boolean.class, vehicleId));
    }

    @ParameterizedTest
    @EnumSource(VehicleActivationBlocker.class)
    @DisplayName("Returns conflict when reactivation has an outstanding blocker")
    @Requirement("MT-32")
    void returnsConflictWhenReactivationHasOutstandingBlocker(VehicleActivationBlocker blocker) throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-activation-blocked-" + blocker);
        long typeId = vehicleType(municipalityId, "activation-blocked-type-" + blocker);
        long hubId = hub(municipalityId, "activation-blocked-hub-" + blocker);
        long vehicleId = vehicle("VH-BLOCKED-" + blocker, typeId, hubId, municipalityId, "AVAILABLE", false);
        when(activationBlockerChecker.findBlockers(any(Vehicle.class))).thenReturn(Set.of(blocker));

        mockMvc.perform(patch("/vehicles/{id}/activation", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":true}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(blocker.description())));
        entityManager.flush();
        assertEquals(false, jdbc.queryForObject("select active from vehicle where id = ?", Boolean.class, vehicleId));
    }

    @Test
    @DisplayName("Returns conflict when deactivating a vehicle that is in use")
    @Requirement("MT-32")
    void returnsConflictWhenDeactivatingVehicleInUse() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-activation-in-use");
        long typeId = vehicleType(municipalityId, "activation-in-use-type");
        long hubId = hub(municipalityId, "activation-in-use-hub");
        long vehicleId = vehicle("VH-ACTIVATION-IN-USE", typeId, hubId, municipalityId, "IN_USE", true);

        mockMvc.perform(patch("/vehicles/{id}/activation", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isConflict());
        entityManager.flush();
        assertEquals(true, jdbc.queryForObject("select active from vehicle where id = ?", Boolean.class, vehicleId));
    }

    @Test
    @DisplayName("Returns forbidden when the caller is not a fleet operator")
    void returnsForbiddenWhenCallerIsNotFleetOperator() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-activation-forbidden");
        long typeId = vehicleType(municipalityId, "activation-forbidden-type");
        long hubId = hub(municipalityId, "activation-forbidden-hub");
        long vehicleId = vehicle("VH-ACTIVATION-FORBIDDEN", typeId, hubId, municipalityId, "AVAILABLE", true);

        mockMvc.perform(patch("/vehicles/{id}/activation", vehicleId)
                        .session(session(AppUserRole.FIELD_WORKER, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Returns not found for a vehicle outside the caller's municipality")
    void returnsNotFoundForVehicleOutsideCallersMunicipality() throws Exception {
        long municipalityA = municipality(jdbc, "vehicle-activation-owner");
        long municipalityB = municipality(jdbc, "vehicle-activation-foreign");
        long typeId = vehicleType(municipalityB, "activation-foreign-type");
        long hubId = hub(municipalityB, "activation-foreign-hub");
        long vehicleId = vehicle("VH-ACTIVATION-FOREIGN", typeId, hubId, municipalityB, "AVAILABLE", true);

        mockMvc.perform(patch("/vehicles/{id}/activation", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(patch("/vehicles/{id}/activation", 999999L)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Returns bad request when active is missing")
    void returnsBadRequestWhenActiveIsMissing() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-activation-invalid");
        mockMvc.perform(patch("/vehicles/1/activation")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.active").exists());
    }

    private long vehicleType(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, name, municipalityId);
    }

    private long hub(long municipalityId, String code) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, code);
    }

    private long vehicle(
            String serial, long typeId, long hubId, long municipalityId, String status, boolean active) {
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, active, municipality_id)
                values (?, ?, ?, ?, ?, ?) returning id
                """, Long.class, serial, typeId, hubId, status, active, municipalityId);
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
