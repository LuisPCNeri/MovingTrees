package pt.ua.MovingTree.acceptance;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;

record AcceptanceFixture(
        long municipalityId,
        long teamId,
        long administratorId,
        long workerId,
        long operatorId,
        long technicianId,
        long originHubId,
        long destinationHubId,
        long vehicleTypeId,
        long vehicleId,
        String municipalityName,
        String username,
        String password,
        String vehicleSerial) {

    static AcceptanceFixture create(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        String suffix = "cucumber-" + UUID.randomUUID();
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id", Long.class, suffix);
        long teamId = jdbc.queryForObject(
                "insert into team (municipality_id, name) values (?, ?) returning id",
                Long.class, municipalityId, suffix + "-parks");
        String password = "cucumber-password";
        String passwordHash = passwordEncoder.encode(password);
        long administratorId = user(jdbc, municipalityId, teamId, suffix + "-admin",
                passwordHash, "MUNICIPAL_ADMINISTRATOR");
        long workerId = user(jdbc, municipalityId, teamId, suffix + "-worker",
                passwordHash, "FIELD_WORKER");
        long operatorId = user(jdbc, municipalityId, teamId, suffix + "-operator",
                passwordHash, "FLEET_OPERATOR");
        long technicianId = user(jdbc, municipalityId, teamId, suffix + "-technician",
                passwordHash, "FIELD_TECHNICIAN");
        long originHubId = hub(jdbc, municipalityId, suffix + "-central");
        long destinationHubId = hub(jdbc, municipalityId, suffix + "-garden");
        long vehicleTypeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 60, 48, ?) returning id
                """, Long.class, suffix + "-cargo-bike", municipalityId);
        String vehicleSerial = "MT-CUCUMBER-" + UUID.randomUUID();
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (
                    unique_serial, vehicle_type_id, hub_id, status, active, deleted,
                    battery_percent, pending_maintenance, municipality_id
                ) values (?, ?, ?, 'AVAILABLE', true, false, 80, false, ?) returning id
                """, Long.class, vehicleSerial, vehicleTypeId, originHubId, municipalityId);

        return new AcceptanceFixture(municipalityId, teamId, administratorId, workerId, operatorId,
                technicianId, originHubId, destinationHubId, vehicleTypeId, vehicleId,
                suffix, suffix + "-worker", password, vehicleSerial);
    }

    MockHttpSession session(AppUserRole role, long userId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, userId);
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, teamId);
        return session;
    }

    MockHttpSession administratorSession() {
        return session(AppUserRole.MUNICIPAL_ADMINISTRATOR, administratorId);
    }

    MockHttpSession workerSession() {
        return session(AppUserRole.FIELD_WORKER, workerId);
    }

    MockHttpSession operatorSession() {
        return session(AppUserRole.FLEET_OPERATOR, operatorId);
    }

    MockHttpSession technicianSession() {
        return session(AppUserRole.FIELD_TECHNICIAN, technicianId);
    }

    private static long user(
            JdbcTemplate jdbc, long municipalityId, long teamId, String username, String passwordHash, String role) {
        return jdbc.queryForObject("""
                insert into app_user (
                    municipality_id, team_id, name, username, password_hash, role, status
                ) values (?, ?, ?, ?, ?, ?, 'ACTIVE') returning id
                """, Long.class, municipalityId, teamId, username, username, passwordHash, role);
    }

    private static long hub(JdbcTemplate jdbc, long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 38.72, -9.14) returning id
                """, Long.class, municipalityId, name);
    }
}
