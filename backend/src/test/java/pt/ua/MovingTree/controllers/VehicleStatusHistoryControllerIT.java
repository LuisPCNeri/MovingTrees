package pt.ua.MovingTree.controllers;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
class VehicleStatusHistoryControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Returns paginated status history in chronological order")
    void returnsPaginatedStatusHistoryInChronologicalOrder() throws Exception {
        long municipalityId = municipality(jdbc, "status-history-list");
        long typeId = vehicleType(municipalityId, "status-history-list-type");
        long hubId = hub(municipalityId, "status-history-list-hub");
        long vehicleId = vehicle("VH-STATUS-HISTORY-LIST", typeId, hubId, municipalityId, "IN_USE");
        event(vehicleId, null, "AVAILABLE", "Vehicle registered", "2026-01-01T08:00:00Z");
        event(vehicleId, "AVAILABLE", "RESERVED", "Reserved", "2026-01-01T09:00:00Z");
        event(vehicleId, "RESERVED", "IN_USE", "Trip started", "2026-01-01T10:00:00Z");

        mockMvc.perform(get("/vehicles/{id}/status-history", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .param("page", "0")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").isNumber())
                .andExpect(jsonPath("$.content[0].fromStatus").value(nullValue()))
                .andExpect(jsonPath("$.content[0].toStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.content[0].reason").value("Vehicle registered"))
                .andExpect(jsonPath("$.content[0].occurredAt").isString())
                .andExpect(jsonPath("$.content[1].fromStatus").value("AVAILABLE"))
                .andExpect(jsonPath("$.content[1].toStatus").value("RESERVED"));

        mockMvc.perform(get("/vehicles/{id}/status-history", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].fromStatus").value("RESERVED"))
                .andExpect(jsonPath("$.content[0].toStatus").value("IN_USE"))
                .andExpect(jsonPath("$.content[0].reason").value("Trip started"));
    }

    @Test
    @DisplayName("Returns history for a soft-deleted vehicle in the caller's municipality")
    void returnsHistoryForSoftDeletedVehicle() throws Exception {
        long municipalityId = municipality(jdbc, "status-history-deleted");
        long typeId = vehicleType(municipalityId, "status-history-deleted-type");
        long hubId = hub(municipalityId, "status-history-deleted-hub");
        long vehicleId = vehicle("VH-STATUS-HISTORY-DELETED", typeId, hubId, municipalityId, "OUT_OF_SERVICE");
        event(vehicleId, null, "AVAILABLE", "Vehicle registered", "2026-01-01T08:00:00Z");
        event(vehicleId, "AVAILABLE", "OUT_OF_SERVICE", "Vehicle retired", "2026-01-01T09:00:00Z");
        jdbc.update("update vehicle set deleted = true where id = ?", vehicleId);

        mockMvc.perform(get("/vehicles/{id}/status-history", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[1].toStatus").value("OUT_OF_SERVICE"));
    }

    @Test
    @DisplayName("Returns not found for unknown vehicles and vehicles outside the caller's municipality")
    void returnsNotFoundForUnknownAndForeignVehicles() throws Exception {
        long municipalityA = municipality(jdbc, "status-history-owner");
        long municipalityB = municipality(jdbc, "status-history-foreign");
        long typeId = vehicleType(municipalityB, "status-history-foreign-type");
        long hubId = hub(municipalityB, "status-history-foreign-hub");
        long foreignVehicleId = vehicle("VH-STATUS-HISTORY-FOREIGN", typeId, hubId, municipalityB, "AVAILABLE");

        mockMvc.perform(get("/vehicles/{id}/status-history", foreignVehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/vehicles/{id}/status-history", 999999L)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Returns forbidden when the caller is not a fleet operator")
    void returnsForbiddenWhenCallerIsNotFleetOperator() throws Exception {
        long municipalityId = municipality(jdbc, "status-history-forbidden");
        long typeId = vehicleType(municipalityId, "status-history-forbidden-type");
        long hubId = hub(municipalityId, "status-history-forbidden-hub");
        long vehicleId = vehicle("VH-STATUS-HISTORY-FORBIDDEN", typeId, hubId, municipalityId, "AVAILABLE");

        mockMvc.perform(get("/vehicles/{id}/status-history", vehicleId)
                        .session(session(AppUserRole.FIELD_WORKER, municipalityId)))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,101"})
    @DisplayName("Rejects invalid paging")
    void rejectsInvalidPaging(int page, int size) throws Exception {
        long municipalityId = municipality(jdbc, "status-history-paging-" + page + "-" + size);

        mockMvc.perform(get("/vehicles/{id}/status-history", 1L)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .param("page", String.valueOf(page))
                        .param("size", String.valueOf(size)))
                .andExpect(status().isBadRequest());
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
            String serial, long typeId, long hubId, long municipalityId, String status) {
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, serial, typeId, hubId, status, municipalityId);
    }

    private void event(
            long vehicleId, String fromStatus, String toStatus, String reason, String occurredAt) {
        jdbc.update("""
                insert into vehicle_status_event (vehicle_id, from_status, to_status, reason, occurred_at)
                values (?, ?, ?, ?, ?::timestamptz)
                """, vehicleId, fromStatus, toStatus, reason, occurredAt);
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
