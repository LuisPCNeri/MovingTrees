package pt.ua.MovingTree.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static pt.ua.MovingTree.support.IdentityTestData.municipality;

import jakarta.persistence.EntityManager;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import pt.ua.MovingTree.entities.Hub;
import pt.ua.MovingTree.entities.OccupancyAlert;
import pt.ua.MovingTree.enums.OccupancyLimitType;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@Transactional
@DisplayName("Occupancy alert repository integration tests")
class OccupancyAlertRepositoryIT extends PostgresIntegrationTest {
    @Autowired
    private OccupancyAlertRepository repository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("Raises and clears an active alert while preserving its history")
    @Requirement("MT-34")
    void raisesAndClearsAnActiveAlertWhilePreservingItsHistory() {
        long municipalityId = municipality(jdbc, "occupancy-alert-repository-raise");
        long hubId = hub(municipalityId, "occupancy-alert-repository-raise-hub");
        Hub hub = entityManager.find(Hub.class, hubId);
        OccupancyAlert alert = new OccupancyAlert(hub, OccupancyLimitType.MINIMUM);

        repository.save(alert);
        entityManager.flush();
        entityManager.refresh(alert);

        assertNotNull(alert.getRaisedAt());
        assertNull(alert.getClearedAt());
        assertTrue(repository.existsByHub_IdAndLimitTypeAndClearedAtIsNull(
                hubId, OccupancyLimitType.MINIMUM));
        assertEquals(alert.getId(), repository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(hubId, OccupancyLimitType.MINIMUM)
                .orElseThrow()
                .getId());

        alert.clear(alert.getRaisedAt().plusSeconds(60));
        repository.save(alert);
        entityManager.flush();

        assertFalse(repository.existsByHub_IdAndLimitTypeAndClearedAtIsNull(
                hubId, OccupancyLimitType.MINIMUM));
        assertTrue(repository
                .findFirstByHub_IdAndLimitTypeAndClearedAtIsNull(hubId, OccupancyLimitType.MINIMUM)
                .isEmpty());
        List<OccupancyAlert> history = repository.findByHub_IdOrderByRaisedAtAscIdAsc(hubId);
        assertEquals(1, history.size());
        assertEquals(alert.getRaisedAt().plusSeconds(60), history.getFirst().getClearedAt());
    }

    @Test
    @DisplayName("Returns a hub's alert history in chronological order")
    @Requirement("MT-34")
    void returnsHubAlertHistoryInChronologicalOrder() {
        long municipalityId = municipality(jdbc, "occupancy-alert-repository-history");
        long hubId = hub(municipalityId, "occupancy-alert-repository-history-hub");
        long otherHubId = hub(municipalityId, "occupancy-alert-repository-history-other-hub");

        long firstId = insertAlert(
                hubId, "MINIMUM", "2024-01-01T08:00:00Z", "2024-01-01T09:00:00Z");
        long secondId = insertAlert(hubId, "MAXIMUM", "2024-01-01T09:00:00Z", null);
        long thirdId = insertAlert(
                hubId, "MINIMUM", "2024-01-01T09:00:00Z", "2024-01-01T11:00:00Z");
        insertAlert(otherHubId, "MINIMUM", "2024-01-01T07:00:00Z", null);

        List<OccupancyAlert> history = repository.findByHub_IdOrderByRaisedAtAscIdAsc(hubId);

        assertEquals(List.of(firstId, secondId, thirdId),
                history.stream().map(OccupancyAlert::getId).toList());
        assertEquals(List.of(
                        OccupancyLimitType.MINIMUM,
                        OccupancyLimitType.MAXIMUM,
                        OccupancyLimitType.MINIMUM),
                history.stream().map(OccupancyAlert::getLimitType).toList());
        assertNull(history.get(1).getClearedAt());
    }

    private long hub(long municipalityId, String name) {
        return jdbc.queryForObject("""
                insert into hub (municipality_id, name, latitude, longitude)
                values (?, ?, 0, 0) returning id
                """, Long.class, municipalityId, name);
    }

    private long insertAlert(long hubId, String limitType, String raisedAt, String clearedAt) {
        return jdbc.queryForObject("""
                insert into occupancy_alert (hub_id, limit_type, raised_at, cleared_at)
                values (?, ?, ?::timestamptz, ?::timestamptz) returning id
                """, Long.class, hubId, limitType, raisedAt, clearedAt);
    }
}
