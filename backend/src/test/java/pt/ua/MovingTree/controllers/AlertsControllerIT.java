package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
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
@DisplayName("Occupancy alert listing integration tests")
class AlertsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Returns only the caller municipality's alerts in pages")
    @Requirement("MT-34")
    void returnsOnlyCallerAlertsInPages() throws Exception {
        long municipalityA = municipality(jdbc, "alerts-list-a");
        long municipalityB = municipality(jdbc, "alerts-list-b");
        long hubA1 = insertHub(municipalityA, "Alerts A1");
        long hubA2 = insertHub(municipalityA, "Alerts A2");
        long hubB = insertHub(municipalityB, "Alerts B");
        Instant base = Instant.parse("2026-01-01T10:00:00Z");
        insertAlert(hubA1, "MINIMUM", base.plusSeconds(60), null);
        insertAlert(hubA1, "MAXIMUM", base.plusSeconds(120), null);
        long newestA = insertAlert(hubA2, "MINIMUM", base.plusSeconds(180), null);
        insertAlert(hubB, "MINIMUM", base.plusSeconds(240), null);

        mockMvc.perform(get("/alerts")
                        .param("page", "0")
                        .param("size", "2")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(newestA))
                .andExpect(jsonPath("$.content[0].hub.id").value(hubA2));

        mockMvc.perform(get("/alerts")
                        .param("page", "1")
                        .param("size", "2")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    @DisplayName("Retains cleared alerts and filters by hub, type, and active state")
    @Requirement("MT-34")
    void retainsClearedAlertsAndAppliesFilters() throws Exception {
        long municipalityId = municipality(jdbc, "alerts-filters");
        long hubA = insertHub(municipalityId, "Alerts filter A");
        long hubB = insertHub(municipalityId, "Alerts filter B");
        Instant base = Instant.parse("2026-01-02T10:00:00Z");
        long activeMinimum = insertAlert(hubA, "MINIMUM", base.plusSeconds(180), null);
        long clearedMaximum = insertAlert(
                hubA, "MAXIMUM", base.plusSeconds(120), base.plusSeconds(240));
        long otherHubMinimum = insertAlert(hubB, "MINIMUM", base.plusSeconds(60), null);

        mockMvc.perform(get("/alerts")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));

        mockMvc.perform(get("/alerts")
                        .param("active", "true")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].active").value(true));

        mockMvc.perform(get("/alerts")
                        .param("active", "false")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(clearedMaximum))
                .andExpect(jsonPath("$.content[0].active").value(false))
                .andExpect(jsonPath("$.content[0].clearedAt").exists());

        mockMvc.perform(get("/alerts")
                        .param("hubId", Long.toString(hubB))
                        .param("type", "MINIMUM")
                        .param("active", "true")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(otherHubMinimum));

        mockMvc.perform(get("/alerts")
                        .param("hubId", Long.toString(hubA))
                        .param("type", "MINIMUM")
                        .param("active", "true")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(activeMinimum));
    }

    @Test
    @DisplayName("Rejects a hub filter from another municipality")
    void rejectsForeignHubFilter() throws Exception {
        long municipalityA = municipality(jdbc, "alerts-filter-a");
        long municipalityB = municipality(jdbc, "alerts-filter-b");
        long foreignHub = insertHub(municipalityB, "Alerts foreign filter");

        mockMvc.perform(get("/alerts")
                        .param("hubId", Long.toString(foreignHub))
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.hubId").exists());
    }

    @Test
    @DisplayName("Returns forbidden when the caller is not a fleet operator")
    void rejectsNonFleetOperator() throws Exception {
        long municipalityId = municipality(jdbc, "alerts-forbidden");

        mockMvc.perform(get("/alerts")
                        .session(session(AppUserRole.MUNICIPAL_ADMINISTRATOR, municipalityId)))
                .andExpect(status().isForbidden());
    }

    private long insertHub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude, green_space)
                values (?, ?, 0, 0, true) returning id
                """, Long.class, municipalityId, name);
    }

    private long insertAlert(
            long hubId, String limitType, Instant raisedAt, Instant clearedAt) {
        return jdbc.queryForObject("""
                insert into occupancy_alert (hub_id, limit_type, raised_at, cleared_at)
                values (?, ?, ?, ?) returning id
                """, Long.class,
                hubId,
                limitType,
                OffsetDateTime.ofInstant(raisedAt, ZoneOffset.UTC),
                clearedAt == null ? null : OffsetDateTime.ofInstant(clearedAt, ZoneOffset.UTC));
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
