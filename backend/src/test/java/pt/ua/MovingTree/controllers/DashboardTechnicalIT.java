package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.support.DashboardTestFixtures;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Dashboard technical indicators integration tests")
class DashboardTechnicalIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MunicipalTechnicalDataRepository dashboardRepository;

    @Test
    @DisplayName("Shows only this municipality's technical metrics and no global infrastructure metrics")
    @Requirement("MT-51")
    void showsOnlyMunicipalityTechnicalMetrics() throws Exception {
        var caller = DashboardTestFixtures.municipality(jdbc, "dashboard-tech-caller");
        var other = DashboardTestFixtures.municipality(jdbc, "dashboard-tech-other");
        Instant occurredAt = Instant.now().minusSeconds(10);
        dashboardRepository.recordApiRequest(
                caller.municipalityId(), occurredAt, "GET", "/vehicles", 200, 20);
        dashboardRepository.recordApiRequest(
                other.municipalityId(), occurredAt, "GET", "/private", 500, 999);

        mockMvc.perform(get("/dashboard/technical")
                        .session(DashboardTestFixtures.administratorSession(caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestCount").value(1))
                .andExpect(jsonPath("$.averageLatencyMs").value(20))
                .andExpect(jsonPath("$.errorRatePercent").value(0))
                .andExpect(jsonPath("$.global").doesNotExist());

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from municipal_api_request_metric
                where municipality_id = ? and request_path = '/dashboard/technical' and status_code = 200
                """, Integer.class, caller.municipalityId()));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from municipal_api_request_metric
                where municipality_id = ? and request_path = '/private'
                """, Integer.class, other.municipalityId()));
    }

    @Test
    @DisplayName("Forbids non-administrator access to municipal technical indicators")
    void forbidsNonAdministrator() throws Exception {
        var fixture = DashboardTestFixtures.municipality(jdbc, "dashboard-tech-forbidden");
        var session = DashboardTestFixtures.administratorSession(fixture);
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_WORKER);

        mockMvc.perform(get("/dashboard/technical").session(session))
                .andExpect(status().isForbidden());
    }
}
