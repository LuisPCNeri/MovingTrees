package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.stream.Stream;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
class VehiclesControllerIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @DisplayName("Registers a vehicle and persists it in the database")
    @Requirement("MT-31")
    void registersVehicleAndPersistsItInTheDatabase() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-register");
        long typeId = vehicleType(municipalityId, "register-type");
        long hubId = hub(municipalityId, "register-hub");

        mockMvc.perform(post("/vehicles")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("VH-REGISTER-001", typeId, hubId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.uniqueSerial").value("VH-REGISTER-001"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.hub.id").value(hubId))
                .andExpect(jsonPath("$.type.id").value(typeId))
                .andExpect(jsonPath("$.municipality.id").value(municipalityId));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle
                where unique_serial = 'VH-REGISTER-001' and vehicle_type_id = ? and hub_id = ?
                  and municipality_id = ? and status = 'AVAILABLE' and deleted = false
                """, Integer.class, typeId, hubId, municipalityId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle_status_event e
                join vehicle v on v.id = e.vehicle_id
                where v.unique_serial = 'VH-REGISTER-001'
                  and e.from_status is null and e.to_status = 'AVAILABLE'
                  and e.reason = 'Vehicle registered'
                """, Integer.class));

        mockMvc.perform(get("/vehicles").session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].uniqueSerial").value("VH-REGISTER-001"));
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    @DisplayName("Rejects missing or blank required vehicle fields")
    @Requirement("MT-31")
    void rejectsMissingOrBlankRequiredFields(String body, String field) throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-register-invalid-" + field + "-" + Math.abs(body.hashCode()));
        mockMvc.perform(post("/vehicles")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors." + field).exists());
    }

    @Test
    @DisplayName("Returns a conflict naming the duplicate serial field")
    @Requirement("MT-31")
    void duplicateSerialReturnsConflictNamingTheField() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-register-duplicate");
        long typeId = vehicleType(municipalityId, "duplicate-type");
        long hubId = hub(municipalityId, "duplicate-hub");
        jdbc.update("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values ('VH-DUPLICATE', ?, ?, 'AVAILABLE', ?)
                """, typeId, hubId, municipalityId);

        mockMvc.perform(post("/vehicles")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("VH-DUPLICATE", typeId, hubId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.uniqueSerial").exists());
    }

    @Test
    @DisplayName("Rejects a hub from another municipality")
    void rejectsHubFromAnotherMunicipality() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-register-hub-owner");
        long otherMunicipalityId = municipality(jdbc, "vehicle-register-hub-foreign");
        long typeId = vehicleType(municipalityId, "hub-owner-type");
        long foreignHubId = hub(otherMunicipalityId, "foreign-hub");

        mockMvc.perform(post("/vehicles")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request("VH-FOREIGN-HUB", typeId, foreignHubId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.hubId").exists());
    }

    @Test
    @DisplayName("Lists only the caller's vehicles and combines filters")
    @Requirement("MT-35")
    void listsOnlyCallersVehiclesAndCombinesFilters() throws Exception {
        long municipalityA = municipality(jdbc, "vehicle-list-a");
        long municipalityB = municipality(jdbc, "vehicle-list-b");
        long typeA1 = vehicleType(municipalityA, "list-type-a1");
        long typeA2 = vehicleType(municipalityA, "list-type-a2");
        long typeB = vehicleType(municipalityB, "list-type-b");
        long hubA1 = hub(municipalityA, "list-hub-a1");
        long hubA2 = hub(municipalityA, "list-hub-a2");
        long hubB = hub(municipalityB, "list-hub-b");
        vehicle("VH-LIST-A1", typeA1, hubA1, municipalityA, "AVAILABLE");
        vehicle("VH-LIST-A2", typeA2, hubA1, municipalityA, "MAINTENANCE");
        vehicle("VH-LIST-A3", typeA1, hubA2, municipalityA, "AVAILABLE");
        vehicle("VH-LIST-B1", typeB, hubB, municipalityB, "AVAILABLE");

        mockMvc.perform(get("/vehicles").session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(3));
        mockMvc.perform(get("/vehicles").param("status", "AVAILABLE")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/vehicles").param("hubId", Long.toString(hubA1))
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/vehicles").param("typeId", Long.toString(typeA1))
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
        mockMvc.perform(get("/vehicles")
                        .param("status", "AVAILABLE")
                        .param("hubId", Long.toString(hubA1))
                        .param("typeId", Long.toString(typeA1))
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].uniqueSerial").value("VH-LIST-A1"));
    }

    @Test
    @DisplayName("Returns 400 for invalid fleet filters")
    void invalidFleetFiltersReturnBadRequest() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-list-invalid");
        mockMvc.perform(get("/vehicles").param("status", "NOT_A_STATUS")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/vehicles").param("hubId", "999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.hubId").exists());
        mockMvc.perform(get("/vehicles").param("page", "-1")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/vehicles").param("size", "101")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Returns an empty page when no vehicles match")
    void returnsEmptyPageWhenNoVehiclesMatch() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-list-empty");
        mockMvc.perform(get("/vehicles").param("status", "IN_USE")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(0))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    @DisplayName("Returns complete vehicle details")
    @Requirement("MT-35")
    void returnsCompleteVehicleDetails() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-detail");
        long typeId = vehicleType(municipalityId, "detail-type");
        long hubId = hub(municipalityId, "Central Hub");
        long vehicleId = vehicle("VH-DETAIL", typeId, hubId, municipalityId, "AVAILABLE");

        mockMvc.perform(get("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(vehicleId))
                .andExpect(jsonPath("$.uniqueSerial").value("VH-DETAIL"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.hub.id").value(hubId))
                .andExpect(jsonPath("$.hub.name").value("Central Hub"))
                .andExpect(jsonPath("$.type.id").value(typeId))
                .andExpect(jsonPath("$.type.name").value("detail-type"))
                .andExpect(jsonPath("$.type.batteryCapacity").value(500))
                .andExpect(jsonPath("$.type.maxLoad").value(120))
                .andExpect(jsonPath("$.type.autonomy").value(80))
                .andExpect(jsonPath("$.municipality.id").value(municipalityId))
                .andExpect(jsonPath("$.municipality.name").value("vehicle-detail"));
    }

    @Test
    @DisplayName("Returns 404 for an unknown or foreign vehicle")
    void returnsNotFoundForUnknownOrForeignVehicle() throws Exception {
        long municipalityA = municipality(jdbc, "vehicle-detail-a");
        long municipalityB = municipality(jdbc, "vehicle-detail-b");
        long typeId = vehicleType(municipalityB, "foreign-detail-type");
        long hubId = hub(municipalityB, "foreign-detail-hub");
        long foreignVehicle = vehicle("VH-FOREIGN-DETAIL", typeId, hubId, municipalityB, "AVAILABLE");

        mockMvc.perform(get("/vehicles/{id}", 999999L)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/vehicles/{id}", foreignVehicle)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityA)))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Updates a vehicle and persists all editable fields")
    @Requirement({"MT-31", "MT-32"})
    void updatesVehicleAndPersistsAllEditableFields() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-update");
        long typeA = vehicleType(municipalityId, "update-type-a");
        long typeB = vehicleType(municipalityId, "update-type-b");
        long hubA = hub(municipalityId, "update-hub-a");
        long hubB = hub(municipalityId, "update-hub-b");
        long vehicleId = vehicle("VH-UPDATE-OLD", typeA, hubA, municipalityId, "AVAILABLE");

        mockMvc.perform(put("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"VH-UPDATE-NEW","vehicleTypeId":%d,"hubId":%d,"status":"MAINTENANCE"}
                                """.formatted(typeB, hubB)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.uniqueSerial").value("VH-UPDATE-NEW"))
                .andExpect(jsonPath("$.status").value("MAINTENANCE"))
                .andExpect(jsonPath("$.type.id").value(typeB))
                .andExpect(jsonPath("$.hub.id").value(hubB));

        entityManager.flush();
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle
                where id = ? and unique_serial = 'VH-UPDATE-NEW' and vehicle_type_id = ?
                  and hub_id = ? and status = 'MAINTENANCE'
                """, Integer.class, vehicleId, typeB, hubB));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle_status_event
                where vehicle_id = ? and from_status = 'AVAILABLE' and to_status = 'MAINTENANCE'
                  and reason = 'Vehicle updated'
                """, Integer.class, vehicleId));
    }

    @Test
    @DisplayName("Rejects a status transition that is not allowed by the lifecycle")
    @Requirement("MT-32")
    void rejectsInvalidStatusTransition() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-update-invalid-transition");
        long typeId = vehicleType(municipalityId, "invalid-transition-type");
        long hubId = hub(municipalityId, "invalid-transition-hub");
        long vehicleId = vehicle("VH-INVALID-TRANSITION", typeId, hubId, municipalityId, "MAINTENANCE");

        mockMvc.perform(put("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"VH-INVALID-TRANSITION","vehicleTypeId":%d,"hubId":%d,"status":"AVAILABLE"}
                                """.formatted(typeId, hubId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("Invalid vehicle status transition: MAINTENANCE -> AVAILABLE"));

        assertEquals("MAINTENANCE", jdbc.queryForObject(
                "select status from vehicle where id = ?", String.class, vehicleId));
        assertEquals(0, jdbc.queryForObject(
                "select count(*) from vehicle_status_event where vehicle_id = ?",
                Integer.class,
                vehicleId));
    }

    @ParameterizedTest
    @MethodSource("activeStatuses")
    @DisplayName("Rejects updates while the vehicle is reserved or on an active trip")
    void rejectsUpdateWhileReservedOrOnActiveTrip(String activeStatus) throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-update-active-" + activeStatus);
        long typeId = vehicleType(municipalityId, "active-type-" + activeStatus);
        long hubId = hub(municipalityId, "active-hub-" + activeStatus);
        long vehicleId = vehicle("VH-ACTIVE-" + activeStatus, typeId, hubId, municipalityId, activeStatus);

        mockMvc.perform(put("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"VH-CHANGED","vehicleTypeId":%d,"hubId":%d,"status":"AVAILABLE"}
                                """.formatted(typeId, hubId)))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("Rejects invalid updates and duplicate serials with field errors")
    void rejectsInvalidUpdateAndDuplicateSerialWithFieldErrors() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-update-invalid");
        long typeId = vehicleType(municipalityId, "invalid-update-type");
        long hubId = hub(municipalityId, "invalid-update-hub");
        long vehicleId = vehicle("VH-UPDATE-TARGET", typeId, hubId, municipalityId, "AVAILABLE");
        vehicle("VH-UPDATE-TAKEN", typeId, hubId, municipalityId, "AVAILABLE");

        mockMvc.perform(put("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"VH-UPDATE-TARGET","vehicleTypeId":%d,"hubId":%d}
                                """.formatted(typeId, hubId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.status").exists());
        mockMvc.perform(put("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"VH-UPDATE-TAKEN","vehicleTypeId":%d,"hubId":%d,"status":"AVAILABLE"}
                                """.formatted(typeId, hubId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.fieldErrors.uniqueSerial").exists());
    }

    @Test
    @DisplayName("Returns 404 when updating an unknown vehicle")
    void returnsNotFoundWhenUpdatingUnknownVehicle() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-update-missing");
        mockMvc.perform(put("/vehicles/999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"uniqueSerial":"VH-MISSING","vehicleTypeId":1,"hubId":1,"status":"AVAILABLE"}
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Soft-deletes an idle vehicle and preserves foreign keys")
    @Requirement("MT-31")
    void softDeletesIdleVehicleAndPreservesForeignKeys() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-delete-idle");
        long typeId = vehicleType(municipalityId, "delete-idle-type");
        long hubId = hub(municipalityId, "delete-idle-hub");
        long vehicleId = vehicle("VH-DELETE-IDLE", typeId, hubId, municipalityId, "AVAILABLE");

        mockMvc.perform(delete("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isNoContent());
        entityManager.flush();

        assertEquals(true, jdbc.queryForObject("select deleted from vehicle where id = ?", Boolean.class, vehicleId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle v
                join vehicle_type vt on vt.id = v.vehicle_type_id
                join hub h on h.id = v.hub_id
                join municipality m on m.id = v.municipality_id
                where v.id = ? and vt.id = ? and h.id = ? and m.id = ?
                """, Integer.class, vehicleId, typeId, hubId, municipalityId));
        mockMvc.perform(get("/vehicles").session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mockMvc.perform(get("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @MethodSource("activeStatuses")
    @DisplayName("Rejects deletion while the vehicle is reserved or on an active trip")
    void rejectsDeleteWhileReservedOrOnActiveTrip(String activeStatus) throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-delete-active-" + activeStatus);
        long typeId = vehicleType(municipalityId, "delete-active-type-" + activeStatus);
        long hubId = hub(municipalityId, "delete-active-hub-" + activeStatus);
        long vehicleId = vehicle("VH-DELETE-" + activeStatus, typeId, hubId, municipalityId, activeStatus);

        mockMvc.perform(delete("/vehicles/{id}", vehicleId)
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isConflict());
        assertEquals(false, jdbc.queryForObject("select deleted from vehicle where id = ?", Boolean.class, vehicleId));
    }

    @Test
    @DisplayName("Returns 404 when deleting an unknown vehicle")
    void returnsNotFoundWhenDeletingUnknownVehicle() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-delete-missing");
        mockMvc.perform(delete("/vehicles/999999")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isNotFound());
    }

    private long vehicleType(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, name, municipalityId);
    }

    private long hub(long municipalityId, String code) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, code);
    }

    private long vehicle(String serial, long typeId, long hubId, long municipalityId, String status) {
        return jdbc.queryForObject("""
                insert into vehicle (unique_serial, vehicle_type_id, hub_id, status, municipality_id)
                values (?, ?, ?, ?, ?) returning id
                """, Long.class, serial, typeId, hubId, status, municipalityId);
    }

    private String request(String serial, long typeId, long hubId) {
        return "{\"uniqueSerial\":\"" + serial + "\",\"vehicleTypeId\":" + typeId + ",\"hubId\":" + hubId + "}";
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        return session;
    }

    private static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("""
                        {"vehicleTypeId":1,"hubId":1}
                        """, "uniqueSerial"),
                Arguments.of("""
                        {"uniqueSerial":" ","vehicleTypeId":1,"hubId":1}
                        """, "uniqueSerial"),
                Arguments.of("""
                        {"uniqueSerial":"VH-1","hubId":1}
                        """, "vehicleTypeId"),
                Arguments.of("""
                        {"uniqueSerial":"VH-1","vehicleTypeId":1}
                        """, "hubId"));
    }

    private static Stream<Arguments> activeStatuses() {
        return Stream.of(Arguments.of("RESERVED"), Arguments.of("IN_USE"));
    }
}
