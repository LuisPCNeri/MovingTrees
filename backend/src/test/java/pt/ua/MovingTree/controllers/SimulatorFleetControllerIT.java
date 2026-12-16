package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.support.PostgresIntegrationTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class SimulatorFleetControllerIT extends PostgresIntegrationTest {
    private static final String API_KEY = "test-simulator-api-key";
    private static final String DEMO_MUNICIPALITY = "demo-municipality";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void returnsVehiclesCapacitiesAndHubCoordinatesFromDatabase() throws Exception {
        MvcResult result = mockMvc.perform(get("/internal/simulator/fleet")
                        .header("X-Simulator-Api-Key", API_KEY))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode fleet = objectMapper.readTree(result.getResponse().getContentAsString());

        List<JsonNode> seededVehicles = new ArrayList<>();
        for (JsonNode vehicle : fleet.get("vehicles")) {
            if (vehicle.get("municipality").asText().equals(DEMO_MUNICIPALITY)
                    && vehicle.get("serial").asText().startsWith("MT-")) {
                seededVehicles.add(vehicle);
            }
        }
        assertEquals(20, seededVehicles.size());
        assertEquals("MT-CB-01", seededVehicles.get(0).get("serial").asText());
        assertEquals(700, seededVehicles.get(0).get("batteryCapacityWh").asInt());
        assertEquals("MT-EB-01", seededVehicles.get(10).get("serial").asText());
        assertEquals(450, seededVehicles.get(10).get("batteryCapacityWh").asInt());

        List<JsonNode> seededHubs = new ArrayList<>();
        for (JsonNode hub : fleet.get("hubs")) {
            if (hub.get("municipality").asText().equals(DEMO_MUNICIPALITY)) {
                seededHubs.add(hub);
            }
        }
        assertEquals(2, seededHubs.size());
        assertEquals("botanical-hub", seededHubs.get(0).get("hub").asText());
        assertEquals(38.7238, seededHubs.get(0).get("latitude").asDouble());
        assertEquals(-9.1358, seededHubs.get(0).get("longitude").asDouble());
        assertEquals("central-hub", seededHubs.get(1).get("hub").asText());
        assertEquals(38.7223, seededHubs.get(1).get("latitude").asDouble());
        assertEquals(-9.1393, seededHubs.get(1).get("longitude").asDouble());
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
