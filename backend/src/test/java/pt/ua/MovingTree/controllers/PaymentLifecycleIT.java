package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MvcResult;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.support.PostgresIntegrationTest;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Payment lifecycle integration tests")
class PaymentLifecycleIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BatteryTelemetryStore batteryTelemetryStore;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Reservation, trip close, and payment ledger record hold, release, and overtime")
    @Requirement("MT-41")
    void completesReservationTripAndPaymentLedgerFlow() throws Exception {
        Fixture fixture = fixture();
        batteryTelemetryStore.update(fixture.municipalityName(), fixture.serial(), 80.0, Instant.now());

        MvcResult reservationResult = mockMvc.perform(post("/reservations/immediate")
                        .session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":1}"))
                .andExpect(status().isCreated())
                .andReturn();
        long reservationId = objectMapper.readTree(reservationResult.getResponse().getContentAsString())
                .path("id").asLong();

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where reservation_id = ? and entry_type = 'DEPOSIT_HOLD' and amount = 10.00
                  and test_transaction = true
                """, Integer.class, reservationId));

        MvcResult started = mockMvc.perform(post("/trips")
                        .session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":" + reservationId + "}"))
                .andExpect(status().isCreated())
                .andReturn();
        long tripId = objectMapper.readTree(started.getResponse().getContentAsString()).path("id").asLong();
        jdbc.update("update trip set started_at = ? where id = ?",
                java.sql.Timestamp.from(Instant.now().minusSeconds(120)), tripId);

        mockMvc.perform(post("/trips/{id}/end", tripId)
                        .session(session(fixture))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hubId\":" + fixture.hubId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAST"));
        mockMvc.perform(get("/trips/{id}/charges", tripId).session(session(fixture)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deposit").value(10))
                .andExpect(jsonPath("$.overtime").value(0.5))
                .andExpect(jsonPath("$.total").value(10.5));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where trip_id = ? and entry_type = 'DEPOSIT_RELEASE' and amount = -10.00
                  and test_transaction = true
                """, Integer.class, tripId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where trip_id = ? and entry_type = 'OVERTIME_CHARGE' and amount = 0.50
                  and test_transaction = true
                """, Integer.class, tripId));
        assertEquals(3, jdbc.queryForObject("""
                select count(*) from ledger_entry
                where reservation_id = ? and municipality_id = ? and team_id = ?
                  and worker_id = ? and vehicle_id = ? and test_transaction = true
                """, Integer.class, reservationId, fixture.municipalityId(), fixture.teamId(),
                fixture.workerId(), fixture.vehicleId()));
    }

    private Fixture fixture() {
        String suffix = "payment-flow-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject("""
                insert into municipality (name, max_reservation_duration_minutes, deposit_amount,
                    overtime_rate_per_minute)
                values (?, 1, 10.00, 0.50) returning id
                """, Long.class, suffix);
        long teamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, ?) returning id
                """, Long.class, municipalityId, suffix);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 100, 50, ?) returning id
                """, Long.class, suffix, municipalityId);
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, suffix);
        String serial = "MT-PAY-" + UUID.randomUUID();
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, typeId, hubId, municipalityId);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, ?, ?, 'hash', 'FIELD_WORKER', 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, suffix, suffix);
        return new Fixture(municipalityId, workerId, teamId, vehicleId, hubId, suffix, serial);
    }

    private MockHttpSession session(Fixture fixture) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_WORKER);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, fixture.municipalityId());
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, fixture.workerId());
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, fixture.teamId());
        return session;
    }

    private record Fixture(
            long municipalityId, long workerId, long teamId, long vehicleId, long hubId,
            String municipalityName, String serial) {
    }
}
