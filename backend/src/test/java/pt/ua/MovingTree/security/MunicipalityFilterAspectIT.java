package pt.ua.MovingTree.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;
import static pt.ua.MovingTree.support.IdentityTestData.team;
import static pt.ua.MovingTree.support.IdentityTestData.user;

import jakarta.persistence.EntityManager;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Import(MunicipalityFilterAspectIT.ProbeService.class)
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
@DisplayName("Municipality filter aspect integration tests")
class MunicipalityFilterAspectIT extends PostgresIntegrationTest {
    @Autowired
    private AppUserRepository userRepository;
    @Autowired
    private ProbeService probeService;
    @Autowired
    private JdbcTemplate jdbc;

    private final List<String> suffixes = new ArrayList<>();

    @AfterEach
    void clearRequestContextAndFixtures() {
        RequestContextHolder.resetRequestAttributes();
        for (String suffix : suffixes) {
            jdbc.update("delete from app_user where username like ?", suffix + "%");
            jdbc.update("delete from team where name like ?", suffix + "%");
            jdbc.update("delete from municipality where name like ?", suffix + "%");
        }
        suffixes.clear();
    }

    @Test
    @DisplayName("Filters a repository query that runs without a service transaction")
    void filtersRepositoryQueryWithoutExternalTransaction() {
        Fixture caller = fixture("filter-direct-caller");
        Fixture other = fixture("filter-direct-other");

        authenticateAs(caller.municipalityId());

        assertTrue(userRepository.findByUsername(caller.username()).isPresent());
        assertTrue(userRepository.findByUsername(other.username()).isEmpty());
    }

    @Test
    @DisplayName("Keeps the filter active for later ORM queries in the service transaction")
    void keepsFilterActiveForQueriesAfterRepositoryReturns() {
        Fixture caller = fixture("filter-service-caller");
        Fixture other = fixture("filter-service-other");

        authenticateAs(caller.municipalityId());

        List<String> usernames = probeService.usernamesAfterRepositoryCall(caller.username());

        assertEquals(List.of(caller.username()), usernames);
    }

    private Fixture fixture(String label) {
        String suffix = label + "-" + UUID.randomUUID();
        suffixes.add(suffix);
        long municipalityId = municipality(jdbc, suffix);
        long teamId = team(jdbc, municipalityId, suffix);
        String username = suffix + "-user";
        user(jdbc, municipalityId, teamId, "User " + suffix, username, "FLEET_OPERATOR");
        return new Fixture(municipalityId, username);
    }

    private void authenticateAs(long municipalityId) {
        MockHttpSession session = new MockHttpSession();
        session.setAttribute(HttpSessionCallerContext.MUNICIPALITY_ID_ATTRIBUTE, municipalityId);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setSession(session);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    private record Fixture(long municipalityId, String username) {
    }

    public static class ProbeService {
        private final AppUserRepository userRepository;
        private final EntityManager entityManager;

        public ProbeService(AppUserRepository userRepository, EntityManager entityManager) {
            this.userRepository = userRepository;
            this.entityManager = entityManager;
        }

        @Transactional
        public List<String> usernamesAfterRepositoryCall(String username) {
            userRepository.findByUsername(username).orElseThrow();
            return entityManager.createQuery("select u.username from AppUser u", String.class)
                    .getResultList();
        }
    }
}
