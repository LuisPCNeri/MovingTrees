package pt.ua.MovingTree.entities;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import pt.ua.MovingTree.repositories.MunicipalRuleVersionRepository;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Municipal rules version schema integration tests")
class MunicipalRulesVersionIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private MunicipalRuleVersionRepository versionRepository;

    @Test
    @DisplayName("Migration seeds version one with the existing municipal defaults")
    void migrationSeedsInitialRules() {
        Long municipalityId = jdbc.queryForObject(
                "select id from municipality where name = 'demo-municipality'", Long.class);

        assertEquals(1, jdbc.queryForObject(
                "select count(*) from municipal_rule_version where municipality_id = ?",
                Integer.class, municipalityId));
        assertEquals(120, jdbc.queryForObject(
                "select max_trip_duration_minutes from municipal_rule_version where municipality_id = ?",
                Integer.class, municipalityId));
        assertEquals(90, jdbc.queryForObject(
                "select availability_target_percent from municipal_rule_version where municipality_id = ?",
                Integer.class, municipalityId));
        assertEquals(1, jdbc.queryForObject("""
                select count(*) from information_schema.columns
                where table_name = 'reservation' and column_name = 'rule_snapshot'
                """, Integer.class));
    }

    @Test
    @DisplayName("Looks up the version effective on a requested date within one municipality")
    void looksUpRuleVersionByDateAndMunicipality() {
        long municipalityA = municipality("rules-lookup-a");
        long municipalityB = municipality("rules-lookup-b");
        long versionA1 = version(municipalityA, 1, "2035-01-01T00:00:00Z", 120, "1.00");
        version(municipalityA, 2, "2035-06-01T00:00:00Z", 180, "2.00");
        long versionB1 = version(municipalityB, 1, "2035-01-01T00:00:00Z", 240, "3.00");

        var betweenVersions = versionRepository.findEffectiveAt(
                municipalityA, Instant.parse("2035-03-01T00:00:00Z")).orElseThrow();
        var afterSecondVersion = versionRepository.findEffectiveAt(
                municipalityA, Instant.parse("2035-07-01T00:00:00Z")).orElseThrow();
        var isolatedVersion = versionRepository.findEffectiveAt(
                municipalityB, Instant.parse("2035-03-01T00:00:00Z")).orElseThrow();

        assertEquals(versionA1, betweenVersions.getId());
        assertEquals(120, betweenVersions.getMaxTripDurationMinutes());
        assertEquals(180, afterSecondVersion.getMaxTripDurationMinutes());
        assertEquals(versionB1, isolatedVersion.getId());
        assertEquals(240, isolatedVersion.getMaxTripDurationMinutes());
    }

    @Test
    @DisplayName("Keeps a saved historical rules version unchanged when a new version is inserted")
    void keepsHistoricalVersionUnchanged() {
        long municipalityId = municipality("rules-history-immutable");
        long initialVersionId = version(municipalityId, 1, "2035-01-01T00:00:00Z", 120, "10.00");
        version(municipalityId, 2, "2035-06-01T00:00:00Z", 180, "15.00");

        assertEquals(120, jdbc.queryForObject(
                "select max_trip_duration_minutes from municipal_rule_version where id = ?",
                Integer.class, initialVersionId));
        assertEquals(new BigDecimal("10.00"), jdbc.queryForObject(
                "select deposit_amount from municipal_rule_version where id = ?",
                BigDecimal.class, initialVersionId));
    }

    private long municipality(String prefix) {
        return jdbc.queryForObject(
                "insert into municipality (name) values (?) returning id",
                Long.class, prefix + "-" + UUID.randomUUID());
    }

    private long version(long municipalityId, int number, String effectiveAt, int maxDuration, String deposit) {
        return jdbc.queryForObject("""
                insert into municipal_rule_version (
                    municipality_id, version_number, effective_at, max_trip_duration_minutes,
                    minimum_battery_percent, pickup_window_minutes, deposit_amount,
                    overtime_rate_per_minute, availability_target_percent
                ) values (?, ?, ?, ?, 25, 15, ?, 0, 90) returning id
                """, Long.class, municipalityId, number, Timestamp.from(Instant.parse(effectiveAt)), maxDuration,
                new BigDecimal(deposit));
    }
}
