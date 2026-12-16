package pt.ua.MovingTree.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;
import static pt.ua.MovingTree.support.IdentityTestData.team;
import static pt.ua.MovingTree.support.IdentityTestData.user;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthControllerIT extends PostgresIntegrationTest {
    private static final String PASSWORD = "correct-password";

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    @Requirement("MT-30")
    void refusesInactiveUserStoredInDatabase() throws Exception {
        Fixture fixture = createUser("INACTIVE", "FIELD_WORKER");

        HttpResponse<String> response = login(fixture.username());

        assertEquals(401, response.statusCode());
        assertEquals("{\"message\":\"Invalid credentials\",\"fieldErrors\":{}}", response.body());
    }

    @Test
    @Requirement("MT-30")
    void successfulLoginSetsJsessionIdCookieAcceptedByProtectedEndpoint() throws Exception {
        Fixture fixture = createUser("ACTIVE", "MUNICIPAL_ADMINISTRATOR");

        HttpResponse<String> response = login(fixture.username());

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"id\":" + fixture.userId()));
        assertTrue(response.body().contains("\"teamId\":" + fixture.teamId()));

        String setCookie = response.headers().firstValue("set-cookie").orElse(null);
        assertNotNull(setCookie);
        assertTrue(setCookie.startsWith("JSESSIONID="), setCookie);
        String cookiePair = setCookie.split(";", 2)[0];
        assertTrue(cookiePair.length() > "JSESSIONID=".length(), setCookie);

        HttpRequest protectedRequest = HttpRequest.newBuilder(URI.create(url("/teams")))
                .header("Cookie", cookiePair)
                .GET()
                .build();
        HttpResponse<String> protectedResponse = httpClient.send(
                protectedRequest,
                HttpResponse.BodyHandlers.ofString());

        assertEquals(200, protectedResponse.statusCode());
        assertTrue(protectedResponse.body().contains(fixture.teamName()));
    }

    @Test
    void logoutInvalidatesSessionAndRejectsCookieReuse() throws Exception {
        Fixture fixture = createUser("ACTIVE", "MUNICIPAL_ADMINISTRATOR");
        String cookie = cookiePair(login(fixture.username()));

        assertEquals(200, getCurrentProfile(cookie).statusCode());

        HttpResponse<String> logout = logout(cookie);
        assertEquals(204, logout.statusCode());
        assertEquals("", logout.body());

        assertEquals(401, getCurrentProfile(cookie).statusCode());
        assertEquals(401, logout(cookie).statusCode());
    }

    @Test
    void logoutWithoutAuthenticatedSessionReturnsUnauthorized() throws Exception {
        HttpResponse<String> response = logout(null);

        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("Authentication required"));
    }

    @Test
    @Requirement("MT-30")
    void currentProfileRequiresSessionAndReflectsRoleAfterRelogin() throws Exception {
        HttpResponse<String> missingSession = getCurrentProfile(null);
        assertEquals(401, missingSession.statusCode());
        assertTrue(missingSession.body().contains("Authentication required"));

        Fixture fixture = createUser("ACTIVE", "FIELD_WORKER");
        HttpResponse<String> initialLogin = login(fixture.username());
        String initialCookie = cookiePair(initialLogin);
        HttpResponse<String> initialProfile = getCurrentProfile(initialCookie);

        assertEquals(200, initialProfile.statusCode());
        assertTrue(initialProfile.body().contains("\"role\":\"FIELD_WORKER\""));
        assertTrue(initialProfile.body().contains("\"teamId\":" + fixture.teamId()));
        assertTrue(initialProfile.body().contains("\"municipalityId\":" + fixture.municipalityId()));
        assertTrue(initialProfile.body().contains("\"VEHICLE_RECOMMENDATIONS\""));

        jdbc.update("update app_user set role = 'FLEET_OPERATOR' where id = ?", fixture.userId());
        HttpResponse<String> reLogin = login(fixture.username());
        HttpResponse<String> updatedProfile = getCurrentProfile(cookiePair(reLogin));

        assertEquals(200, updatedProfile.statusCode());
        assertTrue(updatedProfile.body().contains("\"role\":\"FLEET_OPERATOR\""));
        assertTrue(updatedProfile.body().contains("\"FLEET_MANAGEMENT\""));
        assertTrue(!updatedProfile.body().contains("\"VEHICLE_RECOMMENDATIONS\""));
    }

    private HttpResponse<String> login(String username) throws Exception {
        String body = """
                {"username":"%s","password":"%s"}
                """.formatted(username, PASSWORD);
        HttpRequest request = HttpRequest.newBuilder(URI.create(url("/auth/login")))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> getCurrentProfile(String cookiePair) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url("/auth/me"))).GET();
        if (cookiePair != null) {
            request.header("Cookie", cookiePair);
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> logout(String cookiePair) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url("/auth/logout"))).POST(
                HttpRequest.BodyPublishers.noBody());
        if (cookiePair != null) {
            request.header("Cookie", cookiePair);
        }
        return httpClient.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String cookiePair(HttpResponse<String> response) {
        String setCookie = response.headers().firstValue("set-cookie").orElseThrow();
        return setCookie.split(";", 2)[0];
    }

    private Fixture createUser(String status, String role) {
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String username = "auth-" + suffix + "@example.test";
        String municipalityName = "Auth Municipality " + suffix;
        String teamName = "Auth Team " + suffix;
        long municipalityId = municipality(jdbc, municipalityName);
        long teamId = team(jdbc, municipalityId, teamName);
        long userId = user(
                jdbc,
                municipalityId,
                teamId,
                "Auth Test User",
                username,
                role,
                status);
        jdbc.update(
                "update app_user set password_hash = ? where id = ?",
                passwordEncoder.encode(PASSWORD),
                userId);
        return new Fixture(userId, municipalityId, teamId, username, teamName);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private record Fixture(long userId, long municipalityId, long teamId, String username, String teamName) {
    }
}
