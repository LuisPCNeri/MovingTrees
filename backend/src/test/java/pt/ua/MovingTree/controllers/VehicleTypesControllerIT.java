package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.stream.Stream;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.Arguments;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class VehicleTypesControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("Creates a vehicle type in the caller's municipality")
    @Requirement("MT-31")
    void createsVehicleTypeOnceInCallersMunicipality() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-create");

        mockMvc.perform(post("/vehicle-types")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"E-Scooter X1","batteryCapacity":500,"maxLoad":120,"autonomy":80}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.name").value("E-Scooter X1"))
                .andExpect(jsonPath("$.municipalityId").value(municipalityId));

        assertEquals(1, jdbc.queryForObject(
                "select count(*) from vehicle_type where name = 'E-Scooter X1'", Integer.class));
        assertEquals(municipalityId, jdbc.queryForObject(
                "select municipality_id from vehicle_type where name = 'E-Scooter X1'", Long.class));
    }

    @Test
    @DisplayName("Rejects a duplicate vehicle type name with a field error")
    @Requirement("MT-31")
    void rejectsDuplicateVehicleTypeName() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-duplicate-name");
        jdbc.update("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Repeated Type', 100, 20, 50, ?)
                """, municipalityId);

        mockMvc.perform(post("/vehicle-types")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Repeated Type","batteryCapacity":500,"maxLoad":120,"autonomy":80}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Vehicle type name already exists: Repeated Type"))
                .andExpect(jsonPath("$.fieldErrors.name").value("must be unique"));
    }

    @ParameterizedTest
    @MethodSource("invalidPayloads")
    @DisplayName("Rejects invalid vehicle type payload fields")
    @Requirement("MT-31")
    void rejectsInvalidFields(String body, String field) throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-invalid-" + field + "-" + Math.abs(body.hashCode()));
        mockMvc.perform(post("/vehicle-types")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + field).exists());
    }

    @Test
    @DisplayName("Rejects non-fleet operators")
    void rejectsNonOperator() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-forbidden");
        mockMvc.perform(post("/vehicle-types")
                        .session(session(AppUserRole.FIELD_WORKER, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"E-Scooter","batteryCapacity":1,"maxLoad":1,"autonomy":1}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Allows active field worker to list vehicle types and keeps write methods forbidden")
    void fieldWorkerCanListButCannotWriteVehicleTypes() throws Exception {
        long municipalityId = municipality(jdbc, "vt-field-worker-access");
        long teamId = pt.ua.MovingTree.support.IdentityTestData.team(jdbc, municipalityId, "vt-team");
        long workerId = pt.ua.MovingTree.support.IdentityTestData.user(
                jdbc, municipalityId, teamId, "Paulo", "paulo-vt", "FIELD_WORKER", "ACTIVE");
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('E-Bike', 500, 15, 40, ?) returning id
                """, Long.class, municipalityId);
        jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Cargo', 700, 60, 50, ?) returning id
                """, Long.class, municipalityId);
        jdbc.update("""
                insert into team_vehicle_type_restriction (municipality_id, team_id, vehicle_type_id)
                values (?, ?, ?)
                """, municipalityId, teamId, typeId);

        MockHttpSession workerSession = session(AppUserRole.FIELD_WORKER, municipalityId);
        workerSession.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, workerId);

        mockMvc.perform(get("/vehicle-types").session(workerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Cargo"));

        mockMvc.perform(post("/vehicle-types")
                        .session(workerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New","batteryCapacity":1,"maxLoad":1,"autonomy":1}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/vehicle-types/{id}", typeId)
                        .session(workerSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New","batteryCapacity":1,"maxLoad":1,"autonomy":1}
                                """))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/vehicle-types/{id}", typeId).session(workerSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Lists vehicle types and returns an empty list when none exist")
    @Requirement("MT-31")
    void listsVehicleTypesAndReturnsEmptyListWhenNoneExist() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-list-empty");
        mockMvc.perform(get("/vehicle-types")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }


    @Test
    @DisplayName("Lets a municipal administrator list every vehicle type, including restricted ones, but not write")
    @Requirement("MT-50")
    void municipalAdministratorCanListAllVehicleTypes() throws Exception {
        long municipalityId = municipality(jdbc, "vt-admin-list");
        long teamId = pt.ua.MovingTree.support.IdentityTestData.team(jdbc, municipalityId, "vt-admin-team");
        long tricycleId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Tricycle', 900, 150, 35, ?) returning id
                """, Long.class, municipalityId);
        jdbc.update("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Cargo', 700, 60, 50, ?)
                """, municipalityId);
        jdbc.update("""
                insert into team_vehicle_type_restriction (municipality_id, team_id, vehicle_type_id)
                values (?, ?, ?)
                """, municipalityId, teamId, tricycleId);
        MockHttpSession adminSession = session(AppUserRole.MUNICIPAL_ADMINISTRATOR, municipalityId);

        mockMvc.perform(get("/vehicle-types").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("Cargo"))
                .andExpect(jsonPath("$[1].name").value("Tricycle"));
        mockMvc.perform(post("/vehicle-types")
                        .session(adminSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New","batteryCapacity":1,"maxLoad":1,"autonomy":1}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Rejects field worker vehicle type list without user identity")
    void rejectsFieldWorkerVehicleTypeListWithoutUserIdentity() throws Exception {
        long municipalityId = municipality(jdbc, "vt-fw-no-user");
        mockMvc.perform(get("/vehicle-types").session(session(AppUserRole.FIELD_WORKER, municipalityId)))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Lists only vehicle types from the caller's municipality")
    @Requirement("MT-31")
    void listsOnlyVehicleTypesFromCallersMunicipality() throws Exception {
        long municipalityA = municipality(jdbc, "vehicle-type-list-a");
        long municipalityB = municipality(jdbc, "vehicle-type-list-b");
        jdbc.update("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Type A', 100, 20, 50, ?), ('Type B', 200, 30, 60, ?)
                """, municipalityA, municipalityB);

        mockMvc.perform(get("/vehicle-types")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Type A"))
                .andExpect(jsonPath("$[0].municipalityId").value(municipalityA));
    }

    @Test
    @DisplayName("Updates a vehicle type and exposes its new characteristics through linked vehicles")
    @Requirement("MT-31")
    void updatesVehicleTypeAndExistingVehiclesSeeUpdatedCharacteristics() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-update");
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, 'update-hub', 0, 0)
                returning id
                """, Long.class, municipalityId);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Old Type', 400, 100, 60, ?) returning id
                """, Long.class, municipalityId);
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('update-vehicle', ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, typeId, hubId, municipalityId);

        mockMvc.perform(put("/vehicle-types/{id}", typeId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"New Type","batteryCapacity":650,"maxLoad":150,"autonomy":100}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("New Type"))
                .andExpect(jsonPath("$.batteryCapacity").value(650))
                .andExpect(jsonPath("$.maxLoad").value(150))
                .andExpect(jsonPath("$.autonomy").value(100));

        entityManager.flush();
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle v join vehicle_type vt on vt.id = v.vehicle_type_id
                where v.id = ? and vt.battery_capacity = 650 and vt.max_load = 150 and vt.autonomy = 100
                """, Integer.class, vehicleId));
    }

    @Test
    @DisplayName("Rejects invalid updates and returns 404 for an unknown vehicle type")
    @Requirement("MT-31")
    void rejectsInvalidUpdateAndReturnsNotFoundForUnknownType() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-update-invalid");
        mockMvc.perform(put("/vehicle-types/999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Invalid","batteryCapacity":0,"maxLoad":1,"autonomy":1}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.batteryCapacity").exists());
        mockMvc.perform(put("/vehicle-types/999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Missing","batteryCapacity":1,"maxLoad":1,"autonomy":1}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Rejects renaming a vehicle type to an existing name")
    @Requirement("MT-31")
    void rejectsDuplicateNameOnUpdate() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-update-duplicate");
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Taken Name', 100, 20, 50, ?) returning id
                """, Long.class, municipalityId);
        jdbc.update("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Other Type', 100, 20, 50, ?)
                """, municipalityId);

        mockMvc.perform(put("/vehicle-types/{id}", typeId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Other Type","batteryCapacity":650,"maxLoad":150,"autonomy":100}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.name").value("must be unique"));
    }

    @Test
    @DisplayName("Allows a vehicle type to keep its own name on update")
    void allowsKeepingOwnNameOnUpdate() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-update-own-name");
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Own Name', 100, 20, 50, ?) returning id
                """, Long.class, municipalityId);

        mockMvc.perform(put("/vehicle-types/{id}", typeId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Own Name","batteryCapacity":650,"maxLoad":150,"autonomy":100}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Own Name"));
    }

    @Test
    @DisplayName("Deletes an unused vehicle type")
    @Requirement("MT-31")
    void deletesUnusedVehicleType() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-delete-unused");
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('Unused Type', 100, 20, 50, ?) returning id
                """, Long.class, municipalityId);

        mockMvc.perform(delete("/vehicle-types/{id}", typeId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isNoContent());
        entityManager.flush();
        assertEquals(0, jdbc.queryForObject("select count(*) from vehicle_type where id = ?", Integer.class, typeId));
    }

    @Test
    @DisplayName("Preserves the vehicle type and foreign keys when deletion is blocked")
    @Requirement("MT-31")
    void preservesVehicleTypeAndForeignKeysWhenDeletionIsBlocked() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-delete-blocked");
        long hubId = jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, 'blocked-hub', 0, 0)
                returning id
                """, Long.class, municipalityId);
        long typeId = jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values ('In Use Type', 100, 20, 50, ?) returning id
                """, Long.class, municipalityId);
        long vehicleId = jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('blocked-vehicle', ?, ?, 'AVAILABLE', ?) returning id
                """, Long.class, typeId, hubId, municipalityId);

        mockMvc.perform(delete("/vehicle-types/{id}", typeId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Vehicle type is in use and cannot be deleted"));

        assertEquals(1, jdbc.queryForObject("select count(*) from vehicle_type where id = ?", Integer.class, typeId));
        assertEquals(1, jdbc.queryForObject("select count(*) from vehicle where id = ?", Integer.class, vehicleId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle v
                join vehicle_type vt on vt.id = v.vehicle_type_id
                join hub h on h.id = v.hub_id
                join municipality m on m.id = v.municipality_id
                where v.id = ? and vt.id = ? and h.id = ? and m.id = ?
                """, Integer.class, vehicleId, typeId, hubId, municipalityId));
    }

    @Test
    @DisplayName("Returns 404 when deleting an unknown vehicle type")
    void returnsNotFoundWhenDeletingUnknownType() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-delete-missing");
        mockMvc.perform(delete("/vehicle-types/999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isNotFound());
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }

    private static Stream<Arguments> invalidPayloads() {
        return Stream.of(
                Arguments.of("""
                        {"name":" ","batteryCapacity":1,"maxLoad":1,"autonomy":1}
                        """, "name"),
                Arguments.of("""
                        {"name":"Type","batteryCapacity":0,"maxLoad":1,"autonomy":1}
                        """, "batteryCapacity"),
                Arguments.of("""
                        {"name":"Type","batteryCapacity":-5,"maxLoad":1,"autonomy":1}
                        """, "batteryCapacity"),
                Arguments.of("""
                        {"name":"Type","batteryCapacity":1,"maxLoad":0,"autonomy":1}
                        """, "maxLoad"),
                Arguments.of("""
                        {"name":"Type","batteryCapacity":1,"maxLoad":-3,"autonomy":1}
                        """, "maxLoad"),
                Arguments.of("""
                        {"name":"Type","batteryCapacity":1,"maxLoad":1,"autonomy":0}
                        """, "autonomy"),
                Arguments.of("""
                        {"name":"Type","batteryCapacity":1,"maxLoad":1,"autonomy":-10}
                        """, "autonomy"));
    }
}
