package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.support.DashboardTestFixtures;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Dashboard hub distribution integration tests")
class DashboardHubDistributionIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Reports current vehicle counts by hub and excludes another municipality")
    @Requirement("MT-51")
    void reportsHubCountsForCallerMunicipality() throws Exception {
        var caller = DashboardTestFixtures.municipality(jdbc, "dashboard-hubs-caller");
        var other = DashboardTestFixtures.municipality(jdbc, "dashboard-hubs-other");
        long callerHubOne = DashboardTestFixtures.hub(jdbc, caller, "one");
        long callerHubTwo = DashboardTestFixtures.hub(jdbc, caller, "two");
        long otherHub = DashboardTestFixtures.hub(jdbc, other, "one");
        DashboardTestFixtures.vehicle(jdbc, caller, callerHubOne, "a");
        DashboardTestFixtures.vehicle(jdbc, caller, callerHubOne, "b");
        DashboardTestFixtures.vehicle(jdbc, caller, callerHubTwo, "c");
        for (int index = 0; index < 5; index++) {
            DashboardTestFixtures.vehicle(jdbc, other, otherHub, "other-" + index);
        }

        mockMvc.perform(get("/dashboard/hub-distribution")
                        .session(DashboardTestFixtures.administratorSession(caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].vehicleCount").value(2))
                .andExpect(jsonPath("$[1].vehicleCount").value(1));
    }

    @Test
    @DisplayName("Filters hub distribution to the selected hub")
    void filtersDistributionByHubId() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-hubs-filter");
        long firstHub = DashboardTestFixtures.hub(jdbc, fixture, "first");
        long secondHub = DashboardTestFixtures.hub(jdbc, fixture, "second");
        DashboardTestFixtures.vehicle(jdbc, fixture, firstHub, "a");
        DashboardTestFixtures.vehicle(jdbc, fixture, firstHub, "b");
        DashboardTestFixtures.vehicle(jdbc, fixture, secondHub, "c");

        mockMvc.perform(get("/dashboard/hub-distribution")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("hubId", Long.toString(secondHub)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vehicleCount").value(1));
    }
}
