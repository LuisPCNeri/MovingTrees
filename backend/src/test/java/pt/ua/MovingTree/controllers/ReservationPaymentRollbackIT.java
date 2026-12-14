package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Instant;
import java.util.UUID;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.entities.Reservation;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.BatteryTelemetryStore;
import pt.ua.MovingTree.services.TripPaymentProcessor;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Reservation payment rollback integration tests")
class ReservationPaymentRollbackIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BatteryTelemetryStore batteryStore;
    @MockitoBean
    private TripPaymentProcessor paymentProcessor;

    @Test
    @DisplayName("Rolls back reservation creation when the deposit adapter fails")
    @Requirement("MT-41")
    void rollsBackReservationWhenDepositFails() throws Exception {
        Fixture fixture = fixture();
        batteryStore.update(fixture.municipality(), fixture.serial(), 80.0, Instant.now());
        doThrow(new IllegalStateException("test payment adapter failed"))
                .when(paymentProcessor).holdDeposit(any(Reservation.class));

        assertThrows(ServletException.class, () -> mockMvc.perform(post("/reservations/immediate")
                .session(session(fixture))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"vehicleId\":" + fixture.vehicleId() + ",\"durationMinutes\":30}")));

        assertEquals(0, jdbc.queryForObject(
                "select count(*) from reservation where vehicle_id = ?", Integer.class, fixture.vehicleId()));
    }

    private Fixture fixture() {
        String suffix = "payment-rollback-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject("""
                insert into municipality (name, deposit_amount) values (?, 8.00) returning id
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
        return new Fixture(municipalityId, workerId, teamId, vehicleId, suffix, serial);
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
            long municipalityId, long workerId, long teamId, long vehicleId, String municipality, String serial) {
    }
}
