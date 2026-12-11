package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PaymentsControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void listsOnlyCallerMunicipalityMovementsWithTeamAndPeriodFilters() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Fixture municipalityA = fixture("payments-a-" + suffix);
        Fixture municipalityB = fixture("payments-b-" + suffix);
        Instant from = Instant.parse("2026-03-01T00:00:00Z");
        Instant to = Instant.parse("2026-04-01T00:00:00Z");
        insertMovement(municipalityA, "12.50", from.plusSeconds(60), "A deposit");
        insertMovement(municipalityA, "15.00", to.plusSeconds(60), "A outside period");
        insertMovement(municipalityB, "99.00", from.plusSeconds(120), "B deposit");

        mockMvc.perform(get("/payments")
                        .session(session(municipalityA.municipalityId()))
                        .param("teamId", Long.toString(municipalityA.teamId()))
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].teamId").value(municipalityA.teamId()))
                .andExpect(jsonPath("$.content[0].teamName").value(municipalityA.teamName()))
                .andExpect(jsonPath("$.content[0].workerName").value(municipalityA.workerName()))
                .andExpect(jsonPath("$.content[0].vehicleSerial").value(municipalityA.vehicleSerial()))
                .andExpect(jsonPath("$.content[0].amount").value(12.50))
                .andExpect(jsonPath("$.content[0].testTransaction").value(true));

        mockMvc.perform(get("/payments")
                        .session(session(municipalityA.municipalityId()))
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].teamId").value(municipalityA.teamId()))
                .andExpect(jsonPath("$.content[0].amount").value(12.50));
    }

    @Test
    @DisplayName("Shows test transaction details and hides movements from another municipality")
    @Requirement("MT-42")
    void showsTestFlagAndHidesForeignPaymentMovement() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Fixture municipalityA = fixture("payments-detail-a-" + suffix);
        Fixture municipalityB = fixture("payments-detail-b-" + suffix);
        Instant occurredAt = Instant.parse("2026-03-10T12:30:00Z");
        long movementAId = insertMovement(municipalityA, "12.50", occurredAt, "A test deposit");
        long movementBId = insertMovement(municipalityB, "99.00", occurredAt, "B test deposit");

        mockMvc.perform(get("/payments/{id}", movementAId)
                        .session(session(municipalityA.municipalityId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(movementAId))
                .andExpect(jsonPath("$.teamName").value(municipalityA.teamName()))
                .andExpect(jsonPath("$.workerName").value(municipalityA.workerName()))
                .andExpect(jsonPath("$.vehicleSerial").value(municipalityA.vehicleSerial()))
                .andExpect(jsonPath("$.date").value(occurredAt.toString()))
                .andExpect(jsonPath("$.type").value("DEPOSIT_HOLD"))
                .andExpect(jsonPath("$.amount").value(12.50))
                .andExpect(jsonPath("$.testTransaction").value(true));

        mockMvc.perform(get("/payments/{id}", movementBId)
                        .session(session(municipalityA.municipalityId())))
                .andExpect(status().isNotFound());
    }

    @Test
    void excludesForeignTeamAndReturnsEmptyForUnknownLocalTeam() throws Exception {
        String suffix = UUID.randomUUID().toString();
        Fixture municipalityA = fixture("payments-team-a-" + suffix);
        Fixture municipalityB = fixture("payments-team-b-" + suffix);
        Instant from = Instant.parse("2026-03-01T00:00:00Z");
        Instant to = Instant.parse("2026-04-01T00:00:00Z");
        insertMovement(municipalityB, "99.00", from.plusSeconds(60), "B deposit");

        mockMvc.perform(get("/payments")
                        .session(session(municipalityA.municipalityId()))
                        .param("teamId", Long.toString(municipalityB.teamId()))
                        .param("from", from.toString()).param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    private Fixture fixture(String name) {
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, name);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, name + " team");
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, name + " type", municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name + " hub");
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, name + " serial", typeId, hubId, municipalityId);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, name + " worker", name + " user");
        long accountId = jdbc.queryForObject("""
                insert into team_payment_account (municipality_id, team_id) values (?, ?) returning id
                """, Long.class, municipalityId, teamId);
        return new Fixture(municipalityId, teamId, workerId, vehicleId, accountId,
                name + " team", name + " worker", name + " serial");
    }

    private long insertMovement(Fixture fixture, String amount, Instant createdAt, String rule) {
        return jdbc.queryForObject("""
                insert into ledger_entry (
                    municipality_id, team_account_id, team_id, worker_id, vehicle_id,
                    entry_type, amount, test_transaction, rule_snapshot, created_at
                ) values (?, ?, ?, ?, ?, 'DEPOSIT_HOLD', ?, true, jsonb_build_object('rule', ?), ?)
                returning id
                """, Long.class, fixture.municipalityId(), fixture.accountId(), fixture.teamId(), fixture.workerId(),
                fixture.vehicleId(), new java.math.BigDecimal(amount), rule, Timestamp.from(createdAt));
    }

    private MockHttpSession session(long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.MUNICIPAL_ADMINISTRATOR);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }

    private record Fixture(
            long municipalityId,
            long teamId,
            long workerId,
            long vehicleId,
            long accountId,
            String teamName,
            String workerName,
            String vehicleSerial) {
    }
}
