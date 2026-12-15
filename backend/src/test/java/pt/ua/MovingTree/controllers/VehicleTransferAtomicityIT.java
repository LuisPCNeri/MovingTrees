package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@AutoConfigureMockMvc
@DisplayName("Vehicle transfer transaction rollback integration tests")
class VehicleTransferAtomicityIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @AfterEach
    void removeFailureTrigger() {
        jdbc.execute("drop trigger if exists fail_vehicle_transfer_trigger on vehicle");
        jdbc.execute("drop function if exists fail_vehicle_transfer()");
    }

    @Test
    @DisplayName("Rolls back vehicle assignment and both occupancy counts after a transfer failure")
    void rollsBackVehicleAndOccupanciesAfterTransferFailure() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-transfer-atomicity");
        long sourceHubId = hub(municipalityId, "atomicity-source");
        long targetHubId = hub(municipalityId, "atomicity-target");
        long vehicleId = vehicle(municipalityId, sourceHubId, "VH-TRANSFER-ATOMICITY");
        jdbc.execute("""
                create function fail_vehicle_transfer() returns trigger
                language plpgsql
                as $$
                begin
                    if new.hub_id is distinct from old.hub_id then
                        raise exception 'forced transfer failure' using errcode = '23514';
                    end if;
                    return new;
                end;
                $$
                """);
        jdbc.execute("""
                create trigger fail_vehicle_transfer_trigger
                before update of hub_id on vehicle
                for each row execute function fail_vehicle_transfer()
                """);

        mockMvc.perform(post("/vehicles/{id}/transfer", vehicleId)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(targetHubId)))
                .andExpect(status().isConflict());

        assertEquals(sourceHubId, jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, vehicleId));
        assertEquals(1, occupancy(sourceHubId));
        assertEquals(0, occupancy(targetHubId));
    }

    @Test
    @DisplayName("Rejects transfer while a future reservation is still confirmed")
    void rejectsTransferWhileFutureReservationExists() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-transfer-reservation");
        long sourceHubId = hub(municipalityId, "reservation-source");
        long targetHubId = hub(municipalityId, "reservation-target");
        long vehicleId = vehicle(municipalityId, sourceHubId, "VH-TRANSFER-RESERVATION");
        long teamId = jdbc.queryForObject("""
                insert into team (municipality_id, name) values (?, 'reservation-team') returning id
                """, Long.class, municipalityId);
        long workerId = jdbc.queryForObject("""
                insert into app_user (municipality_id, team_id, name, username, password_hash, role, status)
                values (?, ?, 'worker', 'reservation-worker', 'hash', 'FIELD_WORKER', 'ACTIVE')
                returning id
                """, Long.class, municipalityId, teamId);
        OffsetDateTime startsAt = OffsetDateTime.now(ZoneOffset.UTC).plusHours(1);
        jdbc.update("""
                insert into reservation (
                    municipality_id, vehicle_id, user_id, team_id, start_at, end_at, status,
                    max_duration_minutes_snapshot, min_battery_percent_snapshot,
                    pickup_window_minutes_snapshot
                ) values (?, ?, ?, ?, ?, ?, 'CONFIRMED', 120, 25, 15)
                """, municipalityId, vehicleId, workerId, teamId, startsAt, startsAt.plusHours(1));

        mockMvc.perform(post("/vehicles/{id}/transfer", vehicleId)
                        .session(session(municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetHubId":%d}
                                """.formatted(targetHubId)))
                .andExpect(status().isConflict());

        assertEquals(sourceHubId, jdbc.queryForObject(
                "select hub_id from vehicle where id = ?", Long.class, vehicleId));
        assertEquals(1, occupancy(sourceHubId));
        assertEquals(0, occupancy(targetHubId));
    }

    private int occupancy(long hubId) {
        return jdbc.queryForObject("select count(*) from vehicle where hub_id = ?", Integer.class, hubId);
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long vehicle(long municipalityId, long hubId, String serial) {
        long vehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, serial + "-type", municipalityId);
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, serial, vehicleTypeId, hubId, municipalityId);
    }

    private MockHttpSession session(long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FLEET_OPERATOR);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }
}
