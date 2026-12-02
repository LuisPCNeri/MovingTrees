package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.stream.Stream;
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

    @Test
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
                .andExpect(jsonPath("$.hub.id").value(hubId))
                .andExpect(jsonPath("$.type.id").value(typeId))
                .andExpect(jsonPath("$.municipality.id").value(municipalityId));

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from vehicle
                where unique_serial = 'VH-REGISTER-001' and vehicle_type_id = ? and hub_id = ?
                  and municipality_id = ? and status = 'AVAILABLE' and deleted = false
                """, Integer.class, typeId, hubId, municipalityId));
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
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

    private long vehicleType(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into vehicle_type (name, battery_capacity, max_load, autonomy, municipality_id)
                values (?, 500, 120, 80, ?) returning id
                """, Long.class, name, municipalityId);
    }

    private long hub(long municipalityId, String code) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, code, latitude, longitude) values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, code);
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
}
