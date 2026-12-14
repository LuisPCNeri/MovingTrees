package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Municipal rules configuration integration tests")
class MunicipalRulesConfigurationIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Reads the current rules for the authenticated municipality only")
    @Requirement("MT-50")
    void readsOnlyCallersMunicipalRules() throws Exception {
        Fixture caller = fixture("rules-read-caller");
        Fixture other = fixture("rules-read-other");
        jdbc.update("update municipality set deposit_amount = 37.00 where id = ?", other.municipalityId());

        mockMvc.perform(get("/municipalities/me/rules").session(session(caller)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.maxTripDurationMinutes").value(120))
                .andExpect(jsonPath("$.minimumBatteryPercent").value(25))
                .andExpect(jsonPath("$.depositAmount").value(0))
                .andExpect(jsonPath("$.availabilityTargetPercent").value(90));
    }

    @Test
    @DisplayName("Rejects zero trip duration and negative payment values")
    @Requirement("MT-50")
    void rejectsZeroDurationAndNegativePaymentValues() throws Exception {
        Fixture fixture = fixture("rules-invalid-values");

        mockMvc.perform(put("/municipalities/me/rules").session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(0, 25, "-0.01", "0", "[]")))
                .andExpect(status().isBadRequest());

        assertEquals(0, versionCount(fixture));
    }

    @Test
    @DisplayName("Saves a new rules version without changing another municipality")
    @Requirement("MT-50")
    void savesOnlyCallerMunicipalRules() throws Exception {
        Fixture caller = fixture("rules-write-caller");
        Fixture other = fixture("rules-write-other");

        mockMvc.perform(put("/municipalities/me/rules").session(session(caller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(120, 25, "12.00", "0.50", "[]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.depositAmount").value(12));

        assertEquals(new BigDecimal("0.00"), jdbc.queryForObject(
                "select deposit_amount from municipality where id = ?", BigDecimal.class, other.municipalityId()));
        assertEquals(0, versionCount(other));
    }

    @Test
    @DisplayName("Keeps previous municipal rules visible in version history")
    @Requirement("MT-50")
    void retainsPreviousRulesInHistory() throws Exception {
        Fixture fixture = fixture("rules-history");
        putRules(fixture, 120, 25, "10.00");
        putRules(fixture, 180, 30, "15.00");

        mockMvc.perform(get("/municipalities/me/rules/history").session(session(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[1].version").value(2))
                .andExpect(jsonPath("$[1].maxTripDurationMinutes").value(120))
                .andExpect(jsonPath("$[1].depositAmount").value(10))
                .andExpect(jsonPath("$[0].version").value(3))
                .andExpect(jsonPath("$[0].depositAmount").value(15));
    }

    @Test
    @DisplayName("Forbids non-administrator access to municipal rules")
    void forbidsNonAdministrator() throws Exception {
        Fixture fixture = fixture("rules-forbidden");
        MockHttpSession workerSession = new MockHttpSession();
        workerSession.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_WORKER);
        workerSession.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        workerSession.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.administratorId());

        mockMvc.perform(get("/municipalities/me/rules").session(workerSession))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/municipalities/me/rules").session(workerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(120, 25, "0", "0", "[]")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects an attempt to write municipal rules through another municipality's route")
    @Requirement("MT-50")
    void rejectsNonMeMunicipalityRoute() throws Exception {
        Fixture caller = fixture("rules-route-caller");
        Fixture other = fixture("rules-route-other");

        mockMvc.perform(put("/municipalities/{id}/rules", other.municipalityId())
                        .session(session(caller))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(180, 25, "50.00", "1.00", "[]")))
                .andExpect(status().isNotFound());

        assertEquals(0, versionCount(other));
    }

    private void putRules(Fixture fixture, int maxDuration, int minimumBattery, String deposit) throws Exception {
        mockMvc.perform(put("/municipalities/me/rules").session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request(maxDuration, minimumBattery, deposit, "0.50", "[]")))
                .andExpect(status().isOk());
    }

    private String request(int maxDuration, int minBattery, String deposit, String overtime, String restrictions) {
        return """
                {
                  "maxTripDurationMinutes": %d,
                  "minimumBatteryPercent": %d,
                  "pickupWindowMinutes": 15,
                  "hubMinimumOccupancy": 2,
                  "hubMaximumOccupancy": 5,
                  "depositAmount": %s,
                  "overtimeRatePerMinute": %s,
                  "availabilityTargetPercent": 90,
                  "restrictedVehicleTypes": %s
                }
                """.formatted(maxDuration, minBattery, deposit, overtime, restrictions);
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

    private int versionCount(Fixture fixture) {
        return jdbc.queryForObject(
                "select count(*) from municipal_rule_version where municipality_id = ?",
                Integer.class, fixture.municipalityId());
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
