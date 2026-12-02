package pt.ua.MovingTree.controllers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import java.util.stream.Stream;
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

    @Test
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

    @ParameterizedTest
    @MethodSource("invalidPayloads")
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
    void listsVehicleTypesAndReturnsEmptyListWhenNoneExist() throws Exception {
        long municipalityId = municipality(jdbc, "vehicle-type-list-empty");
        mockMvc.perform(get("/vehicle-types")
                        .session(session(AppUserRole.FLEET_OPERATOR, municipalityId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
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
