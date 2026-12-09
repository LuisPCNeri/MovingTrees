package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.HubOccupancyMonitor;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@DisplayName("Vehicle transfer integration tests")
class VehicleTransferControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;
    @MockitoSpyBean
    private HubOccupancyMonitor hubOccupancyMonitor;

    @Test
    @DisplayName("Transfers an idle vehicle and updates derived hub occupancy")
    @Requirement({"MT-33", "MT-34"})
    void transfersVehicleAndUpdatesOccupancy() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-transfer-success");
        long sourceHubId = hub(municipalityId, "transfer-source");
        long targetHubId = hub(municipalityId, "transfer-target");
        long vehicleId = vehicle(municipalityId, sourceHubId, "AVAILABLE", "VH-TRANSFER-SUCCESS");

        mockMvc.perform(post("/vehicles/{id}/transfer", vehicleId)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(targetHubId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vehicleId))
                .andExpect(jsonPath("$.hub.id").value(targetHubId));

        entityManager.flush();
        assertEquals(targetHubId, jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, vehicleId));
        assertEquals(0, occupancy(sourceHubId));
        assertEquals(1, occupancy(targetHubId));
    }

    @Test
    @DisplayName("A transfer triggers occupancy recalculation for both hubs")
    @Requirement({"MT-33", "MT-34"})
    void transferTriggersOccupancyRecalculationForBothHubs() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-transfer-recalculation");
        long sourceHubId = hub(municipalityId, "transfer-recalculation-source");
        long targetHubId = hub(municipalityId, "transfer-recalculation-target");
        long vehicleId = vehicle(
                municipalityId, sourceHubId, "AVAILABLE", "VH-TRANSFER-RECALCULATION");

        mockMvc.perform(post("/vehicles/{id}/transfer", vehicleId)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(targetHubId)))
                .andExpect(status().isOk());

        ArgumentCaptor<Hub> hubs = ArgumentCaptor.forClass(Hub.class);
        verify(hubOccupancyMonitor, times(2)).recalculate(hubs.capture());
        assertEquals(Set.of(sourceHubId, targetHubId),
                hubs.getAllValues().stream().map(Hub::getId).collect(Collectors.toSet()));
    }

    @Test
    @DisplayName("Returns not found for a missing vehicle or target hub")
    @Requirement("MT-33")
    void returnsNotFoundForMissingVehicleOrTargetHub() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-transfer-missing");
        long sourceHubId = hub(municipalityId, "transfer-missing-source");
        long vehicleId = vehicle(municipalityId, sourceHubId, "AVAILABLE", "VH-TRANSFER-MISSING");

        mockMvc.perform(post("/vehicles/{id}/transfer", 999999L)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(sourceHubId)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/vehicles/{id}/transfer", vehicleId)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":999999}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Returns conflict when transferring an in-use vehicle or to its current hub")
    @Requirement("MT-33")
    void rejectsInUseAndSameHubTransfers() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-transfer-conflict");
        long sourceHubId = hub(municipalityId, "transfer-conflict-source");
        long targetHubId = hub(municipalityId, "transfer-conflict-target");
        long inUseVehicle = vehicle(municipalityId, sourceHubId, "IN_USE", "VH-TRANSFER-IN-USE");
        long idleVehicle = vehicle(municipalityId, sourceHubId, "AVAILABLE", "VH-TRANSFER-SAME");

        mockMvc.perform(post("/vehicles/{id}/transfer", inUseVehicle)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(targetHubId)))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/vehicles/{id}/transfer", idleVehicle)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(sourceHubId)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Returns not found when the target hub belongs to another municipality")
    @Requirement("MT-33")
    void treatsForeignTargetHubAsMissing() throws Exception {
        long municipalityA = municipality(jdbc, "vehicle-transfer-owner");
        long municipalityB = municipality(jdbc, "vehicle-transfer-foreign");
        long sourceHubId = hub(municipalityA, "transfer-owner-hub");
        long foreignHubId = hub(municipalityB, "transfer-foreign-hub");
        long vehicleId = vehicle(municipalityA, sourceHubId, "AVAILABLE", "VH-TRANSFER-FOREIGN-HUB");

        mockMvc.perform(post("/vehicles/{id}/transfer", vehicleId)
                        .session(session(municipalityA))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(foreignHubId)))
                .andExpect(status().isNotFound());
    }

    private int occupancy(long hubId) {
        return jdbc.queryForObject("select count(*) from vehicle where hub_id = ?", Integer.class, hubId);
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long vehicle(long municipalityId, long hubId, String vehicleStatus, String serial) {
        long vehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, serial + "-type", municipalityId);
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, serial, vehicleTypeId, hubId, vehicleStatus, municipalityId);
    }

    private MockHttpSession session(long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
