package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.annotation.DirtiesContext;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Municipal payment configuration integration tests")
class MunicipalPaymentConfigurationIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Reads only the authenticated municipality payment configuration")
    @Requirement("MT-41")
    void readsOnlyCallerMunicipalityConfiguration() throws Exception {
        Fixture a = fixture("payment-config-a");
        fixture("payment-config-b");
        jdbc.update("update municipality set deposit_amount = 10.00, overtime_rate_per_minute = 0.50 where id = ?",
                a.municipalityId());

        mockMvc.perform(get("/municipalities/me/payment-config").session(session(a)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(10))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.5));
    }

    @Test
    @DisplayName("Updates one municipality payment configuration without affecting another")
    @Requirement("MT-41")
    void updatesOnlyCallerMunicipalityConfiguration() throws Exception {
        Fixture a = fixture("payment-update-a");
        Fixture b = fixture("payment-update-b");

        mockMvc.perform(put("/municipalities/me/payment-config").session(session(a))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"depositAmount\":15.00,\"overtimeRatePerMinute\":0.25}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositAmount").value(15))
                .andExpect(jsonPath("$.overtimeRatePerMinute").value(0.25));

        assertEquals(new java.math.BigDecimal("0.00"), jdbc.queryForObject(
                "select deposit_amount from municipality where id = ?", java.math.BigDecimal.class,
                b.municipalityId()));
    }

    @Test
    @DisplayName("Rejects negative municipal payment configuration values")
    void rejectsNegativePaymentConfigurationValues() throws Exception {
        Fixture fixture = fixture("payment-update-negative");

        mockMvc.perform(put("/municipalities/me/payment-config").session(session(fixture))
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"depositAmount\":-0.01,\"overtimeRatePerMinute\":0}"))
                .andExpect(status().isBadRequest());
    }

    private Fixture fixture(String prefix) {
        String suffix = prefix + "-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix);
        long administratorId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'MUNICIPAL_ADMINISTRATOR', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        return new Fixture(municipalityId, administratorId);
    }

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.MUNICIPAL_ADMINISTRATOR);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.administratorId());
        return session;
    }

    private record Fixture(long municipalityId, long administratorId) {
    }
}
