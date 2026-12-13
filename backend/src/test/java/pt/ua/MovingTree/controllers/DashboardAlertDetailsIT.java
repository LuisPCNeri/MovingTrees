package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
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
@DisplayName("Dashboard alert details integration tests")
class DashboardAlertDetailsIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Returns not found when a municipality requests another municipality's alert")
    @Requirement("MT-51")
    void hidesForeignMunicipalAlert() throws Exception {
        var caller = DashboardTestFixtures.municipality(jdbc, "dashboard-alert-caller");
        var other = DashboardTestFixtures.municipality(jdbc, "dashboard-alert-other");
        long alertId = alert(other.municipalityId());

        mockMvc.perform(get("/dashboard/alerts/{id}", alertId)
                        .session(DashboardTestFixtures.administratorSession(caller)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Returns the affected component and recent municipal API errors")
    void returnsAlertDetailsAndRecentErrors() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-alert-details");
        long alertId = alert(fixture.municipalityId());
        jdbc.update("""
                insert into municipal_api_request_metric (
                    municipality_id, occurred_at, http_method, request_path, status_code, latency_ms
                ) values (?, ?, 'POST', '/trips', 500, 35)
                """, fixture.municipalityId(), java.sql.Timestamp.from(Instant.now().minusSeconds(10)));

        mockMvc.perform(get("/dashboard/alerts/{id}", alertId)
                        .session(DashboardTestFixtures.administratorSession(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.component").value("API"))
                .andExpect(jsonPath("$.status").value("DEGRADED"))
                .andExpect(jsonPath("$.recentErrors.length()").value(1))
                .andExpect(jsonPath("$.recentErrors[0].requestPath").value("/trips"));
    }

    private long alert(long municipalityId) {
        return jdbc.queryForObject("""
                insert into municipal_service_alert (
                    municipality_id, component, threshold_value, observed_value
                ) values (?, 'API', ?, ?) returning id
                """, Long.class, municipalityId, new BigDecimal("5.0"), new BigDecimal("10.0"));
    }
}
