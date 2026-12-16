package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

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
class FleetSummaryControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Returns counts for every status in enum order, including zero counts")
    @Requirement("MT-32")
    void returnsCountsForEveryStatusIncludingZeroCounts() throws Exception {
        long municipalityId = municipality(jdbc, "fleet-summary-all");
        long typeId = vehicleType(municipalityId, "fleet-summary-all-type");
        long hubA = hub(municipalityId, "fleet-summary-all-hub-a");
        long hubB = hub(municipalityId, "fleet-summary-all-hub-b");
        vehicle("FLEET-SUMMARY-AVAILABLE-1", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-SUMMARY-AVAILABLE-2", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-SUMMARY-MAINTENANCE", typeId, hubA, municipalityId, "MAINTENANCE", true, false);
        vehicle("FLEET-SUMMARY-RESERVED", typeId, hubB, municipalityId, "RESERVED", true, false);

        mockMvc.perform(get("/fleet/summary")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts.length()").value(5))
                .andExpect(jsonPath("$.counts[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.counts[0].count").value(2))
                .andExpect(jsonPath("$.counts[1].status").value("RESERVED"))
                .andExpect(jsonPath("$.counts[1].count").value(1))
                .andExpect(jsonPath("$.counts[2].status").value("IN_USE"))
                .andExpect(jsonPath("$.counts[2].count").value(0))
                .andExpect(jsonPath("$.counts[3].status").value("MAINTENANCE"))
                .andExpect(jsonPath("$.counts[3].count").value(1))
                .andExpect(jsonPath("$.counts[4].status").value("OUT_OF_SERVICE"))
                .andExpect(jsonPath("$.counts[4].count").value(0));
    }

    @Test
    @DisplayName("Combines hub and status filters")
    @Requirement("MT-32")
    void combinesHubAndStatusFilters() throws Exception {
        long municipalityId = municipality(jdbc, "fleet-summary-filters");
        long typeId = vehicleType(municipalityId, "fleet-summary-filters-type");
        long hubA = hub(municipalityId, "fleet-summary-filters-hub-a");
        long hubB = hub(municipalityId, "fleet-summary-filters-hub-b");
        vehicle("FLEET-FILTER-AVAILABLE-1", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-FILTER-AVAILABLE-2", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-FILTER-MAINTENANCE", typeId, hubA, municipalityId, "MAINTENANCE", true, false);
        vehicle("FLEET-FILTER-RESERVED", typeId, hubB, municipalityId, "RESERVED", true, false);

        mockMvc.perform(get("/fleet/summary")
                        .param("hubId", Long.toString(hubA))
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts[0].count").value(2))
                .andExpect(jsonPath("$.counts[1].count").value(0))
                .andExpect(jsonPath("$.counts[3].count").value(1));

        mockMvc.perform(get("/fleet/summary")
                        .param("status", "AVAILABLE")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts[0].count").value(2))
                .andExpect(jsonPath("$.counts[1].count").value(0))
                .andExpect(jsonPath("$.counts[3].count").value(0));

        mockMvc.perform(get("/fleet/summary")
                        .param("hubId", Long.toString(hubA))
                        .param("status", "AVAILABLE")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts[0].count").value(2))
                .andExpect(jsonPath("$.counts[3].count").value(0));
    }

    @Test
    @DisplayName("Filters counts by vehicle activation")
    void filtersByVehicleActivation() throws Exception {
        long municipalityId = municipality(jdbc, "fleet-summary-active");
        long typeId = vehicleType(municipalityId, "fleet-summary-active-type");
        long hubA = hub(municipalityId, "fleet-summary-active-hub-a");
        long hubB = hub(municipalityId, "fleet-summary-active-hub-b");
        vehicle("FLEET-ACTIVE-AVAILABLE", typeId, hubA, municipalityId, "AVAILABLE", true, false);
        vehicle("FLEET-INACTIVE-AVAILABLE", typeId, hubA, municipalityId, "AVAILABLE", false, false);
        vehicle("FLEET-ACTIVE-MAINTENANCE", typeId, hubB, municipalityId, "MAINTENANCE", true, false);

        mockMvc.perform(get("/fleet/summary")
                        .param("active", "true")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts[0].count").value(1))
                .andExpect(jsonPath("$.counts[3].count").value(1));

        mockMvc.perform(get("/fleet/summary")
                        .param("active", "false")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts[0].count").value(1))
                .andExpect(jsonPath("$.counts[3].count").value(0));

        mockMvc.perform(get("/fleet/summary")
                        .param("hubId", Long.toString(hubA))
                        .param("status", "AVAILABLE")
                        .param("active", "true")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.counts[0].count").value(1))
                .andExpect(jsonPath("$.counts[3].count").value(0));
    }

    @Test
    @DisplayName("Rejects invalid status and hub filters")
    void rejectsInvalidFilters() throws Exception {
        long municipalityId = municipality(jdbc, "fleet-summary-invalid");
        long otherMunicipalityId = municipality(jdbc, "fleet-summary-invalid-foreign");
        long foreignHubId = hub(otherMunicipalityId, "fleet-summary-invalid-foreign-hub");

        mockMvc.perform(get("/fleet/summary")
                        .param("status", "NOT_A_STATUS")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/fleet/summary")
                        .param("hubId", "999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.hubId").exists());

        mockMvc.perform(get("/fleet/summary")
                        .param("hubId", Long.toString(foreignHubId))
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.hubId").exists());

        mockMvc.perform(get("/fleet/summary")
                        .param("active", "NOT_A_BOOLEAN")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Returns forbidden when the caller is not a fleet operator")
    void returnsForbiddenWhenCallerIsNotFleetOperator() throws Exception {
        long municipalityId = municipality(jdbc, "fleet-summary-forbidden");

        mockMvc.perform(get("/fleet/summary")
                        .session(session(AppUserRole.FIELD_WORKER, municipalityId)))
                .andExpect(status().isForbidden());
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

    private void vehicle(
            String serial,
            long typeId,
            long hubId,
            long municipalityId,
            String status,
            boolean active,
            boolean deleted) {
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, active, deleted, municipality_id)
                values (?, ?, ?, ?, ?, ?, ?)
                """, serial, typeId, hubId, status, active, deleted, municipalityId);
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
