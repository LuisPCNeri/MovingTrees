package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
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
@DisplayName("Dashboard repair time integration tests")
class DashboardRepairTimeIT extends PostgresIntegrationTest {
    private static final Instant FROM = Instant.parse("2026-03-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-03-08T00:00:00Z");

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Averages only tickets closed within the selected period")
    @Requirement("MT-51")
    void averagesClosedTicketsInSelectedPeriod() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-repair-period");
        long hubId = DashboardTestFixtures.hub(jdbc, fixture, "hub");
        var vehicle = DashboardTestFixtures.vehicle(jdbc, fixture, hubId, "repair");
        DashboardTestFixtures.ticket(jdbc, fixture, vehicle, FROM, FROM.plusSeconds(86400));
        DashboardTestFixtures.ticket(jdbc, fixture, vehicle, FROM, FROM.plusSeconds(12 * 3600));
        DashboardTestFixtures.ticket(jdbc, fixture, vehicle,
                FROM.minusSeconds(30 * 86400), FROM.minusSeconds(29 * 86400));
        DashboardTestFixtures.ticket(jdbc, fixture, vehicle, FROM, null);

        mockMvc.perform(get("/dashboard/repair-time")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("from", FROM.toString())
                        .param("to", TO.toString())
                        .param("hubId", Long.toString(hubId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedTicketCount").value(2))
                .andExpect(jsonPath("$.averageRepairTimeHours").value(18));
    }

    @Test
    @DisplayName("Returns null average repair time when no ticket has been closed")
    @Requirement("MT-51")
    void returnsNullWhenNoClosedTicketExists() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-repair-empty");

        mockMvc.perform(get("/dashboard/repair-time")
                        .session(DashboardTestFixtures.administratorSession(fixture))
                        .param("from", FROM.toString())
                        .param("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.closedTicketCount").value(0))
                .andExpect(jsonPath("$.averageRepairTimeHours").value(org.hamcrest.Matchers.nullValue()));
    }
}
