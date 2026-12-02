package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SimulatorFleetControllerIT extends PostgresIntegrationTest {
    private static final String API_KEY = "test-simulator-api-key";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void returnsVehiclesCapacitiesAndHubCoordinatesFromDatabase() throws Exception {
        mockMvc.perform(get("/internal/simulator/fleet")
                        .header("X-Simulator-Api-Key", API_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles.length()").value(20))
                .andExpect(jsonPath("$.vehicles[0].serial").value("MT-CB-01"))
                .andExpect(jsonPath("$.vehicles[0].batteryCapacityWh").value(700))
                .andExpect(jsonPath("$.vehicles[10].serial").value("MT-EB-01"))
                .andExpect(jsonPath("$.vehicles[10].batteryCapacityWh").value(450))
                .andExpect(jsonPath("$.hubs.length()").value(2))
                .andExpect(jsonPath("$.hubs[0].hub").value("botanical-hub"))
                .andExpect(jsonPath("$.hubs[1].hub").value("central-hub"))
                .andExpect(jsonPath("$.hubs[0].latitude").value(38.7238))
                .andExpect(jsonPath("$.hubs[0].longitude").value(-9.1358));
    }

    @Test
    void rejectsMissingApiKey() throws Exception {
        mockMvc.perform(get("/internal/simulator/fleet"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsIncorrectApiKey() throws Exception {
        mockMvc.perform(get("/internal/simulator/fleet")
                        .header("X-Simulator-Api-Key", "incorrect"))
                .andExpect(status().isUnauthorized());
    }
}
