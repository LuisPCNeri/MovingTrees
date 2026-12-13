package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.stream.Stream;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

/**
 * Role-by-endpoint authorization matrix. Every case is executed twice: the
 * denied role must receive an empty 403 response, while the permitted role must
 * get past the method-level authorization aspect.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthorizationMatrixIT extends PostgresIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;

    @ParameterizedTest(name = "{0} is denied at {1}")
    @MethodSource("endpoints")
    @Requirement("MT-30")
    void deniedRoleReceivesEmptyForbiddenResponse(
            String path, AppUserRole deniedRole, AppUserRole allowedRole) throws Exception {
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values ('matrix-denied') returning id", Long.class);
        MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get(path)
                        .session(session(deniedRole, municipalityId))
                        .accept(MediaType.APPLICATION_JSON))
                .andReturn();

        assertEquals(403, result.getResponse().getStatus(), path);
        assertEquals("", result.getResponse().getContentAsString(), path);
    }

    @ParameterizedTest(name = "{0} is allowed for {2}")
    @MethodSource("endpoints")
    @Requirement("MT-30")
    void allowedRoleIsNotRejectedByAuthorization(
            String path, AppUserRole deniedRole, AppUserRole allowedRole) throws Exception {
        long municipalityId = jdbc.queryForObject(
                "insert into municipality (name) values ('matrix-allowed') returning id", Long.class);
        MvcResult result = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .get(path)
                        .session(session(allowedRole, municipalityId))
                        .accept(MediaType.APPLICATION_JSON))
                .andReturn();

        assertNotEquals(403, result.getResponse().getStatus(), path);
    }

    private static Stream<Arguments> endpoints() {
        return Stream.of(
                Arguments.of("/users", AppUserRole.FIELD_WORKER, AppUserRole.MUNICIPAL_ADMINISTRATOR),
                Arguments.of("/teams", AppUserRole.FIELD_WORKER, AppUserRole.MUNICIPAL_ADMINISTRATOR),
                Arguments.of("/technicians", AppUserRole.FIELD_WORKER, AppUserRole.FLEET_OPERATOR),
                Arguments.of("/technician/tickets", AppUserRole.FIELD_WORKER, AppUserRole.FIELD_TECHNICIAN),
                Arguments.of("/vehicles", AppUserRole.FIELD_WORKER, AppUserRole.FLEET_OPERATOR),
                Arguments.of("/vehicle-types", AppUserRole.FIELD_TECHNICIAN, AppUserRole.FLEET_OPERATOR),
                Arguments.of("/hubs", AppUserRole.FIELD_TECHNICIAN, AppUserRole.FLEET_OPERATOR),
                Arguments.of("/reservations", AppUserRole.MUNICIPAL_ADMINISTRATOR, AppUserRole.FIELD_WORKER),
                Arguments.of("/trips", AppUserRole.MUNICIPAL_ADMINISTRATOR, AppUserRole.FIELD_WORKER),
                Arguments.of("/tickets", AppUserRole.FIELD_WORKER, AppUserRole.FLEET_OPERATOR),
                Arguments.of("/alerts", AppUserRole.FIELD_WORKER, AppUserRole.FLEET_OPERATOR),
                Arguments.of("/payments", AppUserRole.FLEET_OPERATOR, AppUserRole.MUNICIPAL_ADMINISTRATOR),
                Arguments.of("/municipalities/me/rules", AppUserRole.FLEET_OPERATOR, AppUserRole.MUNICIPAL_ADMINISTRATOR),
                Arguments.of("/dashboard/kpis", AppUserRole.FIELD_WORKER, AppUserRole.MUNICIPAL_ADMINISTRATOR),
                Arguments.of("/fleet/summary", AppUserRole.FIELD_WORKER, AppUserRole.FLEET_OPERATOR));
    }

    private MockHttpSession session(AppUserRole role, long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, role);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, 1L);
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, 1L);
        return session;
    }
}
