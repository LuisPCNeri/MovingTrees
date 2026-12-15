package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import pt.ua.MovingTree.dtos.UserResponse;
import pt.ua.MovingTree.dtos.SessionProfileResponse;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.exceptions.InvalidCredentialsException;
import pt.ua.MovingTree.exceptions.UnauthenticatedException;
import pt.ua.MovingTree.security.HttpSessionCallerContext;
import pt.ua.MovingTree.services.SessionProfileService;
import pt.ua.MovingTree.services.UserSignInService;

class AuthControllerTest {
    private UserSignInService userSignInService;
    private SessionProfileService sessionProfileService;
    private MockMvc mockMvc;
    private LocalValidatorFactoryBean validator;

    @BeforeEach
    void setUp() {
        userSignInService = mock(UserSignInService.class);
        sessionProfileService = mock(SessionProfileService.class);
        validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(userSignInService, sessionProfileService))
                .setControllerAdvice(new ApiExceptionHandler())
                .setValidator(validator)
                .build();
    }

    @Test
    void currentProfileReturnsProfileAndRolePermissions() throws Exception {
        SessionProfileResponse profile = new SessionProfileResponse(
                17L,
                "Paulo Worker",
                "paulo@example.test",
                AppUserRole.FIELD_WORKER,
                AppUserStatus.ACTIVE,
                23L,
                41L,
                java.util.List.of("VEHICLE_AVAILABILITY", "RESERVATION_CREATE"));
        when(sessionProfileService.currentProfile()).thenReturn(profile);

        mockMvc.perform(get("/auth/me").session(sessionWithCallerIdentity()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(17))
                .andExpect(jsonPath("$.role").value("FIELD_WORKER"))
                .andExpect(jsonPath("$.municipalityId").value(23))
                .andExpect(jsonPath("$.teamId").value(41))
                .andExpect(jsonPath("$.permissions[0]").value("VEHICLE_AVAILABILITY"))
                .andExpect(jsonPath("$.permissions[1]").value("RESERVATION_CREATE"));
    }

    @Test
    void currentProfileWithoutAuthenticationReturnsUnauthorized() throws Exception {
        when(sessionProfileService.currentProfile()).thenThrow(new UnauthenticatedException());

        mockMvc.perform(get("/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void successfulLoginReturnsProfileAndCreatesCallerSession() throws Exception {
        UserResponse user = new UserResponse(
                17L,
                "Paulo Worker",
                "paulo@example.test",
                AppUserRole.FIELD_WORKER,
                AppUserStatus.ACTIVE,
                23L,
                41L);
        when(userSignInService.signIn("paulo@example.test", "correct-password")).thenReturn(user);

        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"paulo@example.test","password":"correct-password"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(17))
                .andExpect(jsonPath("$.role").value("FIELD_WORKER"))
                .andExpect(jsonPath("$.municipalityId").value(23))
                .andExpect(jsonPath("$.teamId").value(41))
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);
        assertNotNull(session);
        assertEquals(17L, session.getAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE));
        assertEquals(AppUserRole.FIELD_WORKER, session.getAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE));
        assertEquals(23L, session.getAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE));
        assertEquals(41L, session.getAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE));
        assertEquals(41L, new HttpSessionCallerContext(result.getRequest()).teamId());
        verify(userSignInService).signIn("paulo@example.test", "correct-password");
    }

    @Test
    void allCredentialFailuresReturnIdenticalUnauthorizedBody() throws Exception {
        when(userSignInService.signIn("known@example.test", "wrong-password"))
                .thenThrow(new InvalidCredentialsException());
        when(userSignInService.signIn("unknown@example.test", "any-password"))
                .thenThrow(new InvalidCredentialsException());
        when(userSignInService.signIn("inactive@example.test", "correct-password"))
                .thenThrow(new InvalidCredentialsException());

        String wrongPasswordBody = credentialFailure("known@example.test", "wrong-password");
        String unknownUserBody = credentialFailure("unknown@example.test", "any-password");
        String inactiveUserBody = credentialFailure("inactive@example.test", "correct-password");

        assertEquals("{\"message\":\"Invalid credentials\",\"fieldErrors\":{}}", wrongPasswordBody);
        assertEquals(wrongPasswordBody, unknownUserBody);
        assertEquals(wrongPasswordBody, inactiveUserBody);
    }

    @Test
    void blankCredentialsReturnBadRequestWithoutCallingSignInService() throws Exception {
        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"","password":""}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.username").exists())
                .andExpect(jsonPath("$.fieldErrors.password").exists());

        verifyNoInteractions(userSignInService);
    }

    @Test
    void logoutInvalidatesAuthenticatedSession() throws Exception {
        MockHttpSession session = sessionWithCallerIdentity();

        mockMvc.perform(post("/auth/logout").session(session))
                .andExpect(status().isNoContent());

        assertTrue(session.isInvalid());
        verifyNoInteractions(userSignInService, sessionProfileService);
    }

    @Test
    void logoutWithoutSessionReturnsUnauthorized() throws Exception {
        mockMvc.perform(post("/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void logoutWithAnonymousSessionReturnsUnauthorized() throws Exception {
        MockHttpSession session = new MockHttpSession();

        mockMvc.perform(post("/auth/logout").session(session))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    private String credentialFailure(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"%s","password":"%s"}
                                """.formatted(username, password)))
                .andExpect(status().isUnauthorized())
                .andReturn();
        return result.getResponse().getContentAsString();
    }

    private MockHttpSession sessionWithCallerIdentity() {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.USER_ID_ATTRIBUTE, 17L);
        session.setAttribute(HttpSessionCallerContext.ROLE_ATTRIBUTE, AppUserRole.FIELD_WORKER);
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, 23L);
        session.setAttribute(HttpSessionCallerContext.TEAM_ID_ATTRIBUTE, 41L);
        return session;
    }
}
