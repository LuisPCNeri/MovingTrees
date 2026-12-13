package pt.ua.MovingTree.services;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import pt.ua.MovingTree.support.DashboardTestFixtures;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@SpringBootTest
@TestPropertySource(properties = {
    "dashboard.health.scheduler-delay-ms=100",
    "dashboard.health.window-seconds=300"
})
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Municipal service health scheduler integration tests")
class MunicipalServiceHealthMonitorIT extends PostgresIntegrationTest {
    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Scheduler raises one municipal alert and recovers when the error rate clears")
    void schedulerRaisesAndRecoversMunicipalAlert() {
        var fixture = DashboardTestFixtures.municipality(jdbc, "health-scheduler");
        Instant now = Instant.now();
        for (int index = 0; index < 20; index++) {
            jdbc.update("""
                    insert into municipal_api_request_metric (
                        municipality_id, occurred_at, http_method, request_path, status_code, latency_ms
                    ) values (?, ?, 'GET', '/vehicles', ?, 10)
                    """, fixture.municipalityId(), java.sql.Timestamp.from(now.minusSeconds(index)),
                    index == 0 ? 500 : 200);
        }

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from municipal_service_alert
                    where municipality_id = ? and component = 'API' and recovered_at is null
                    """, Integer.class, fixture.municipalityId()));
            assertEquals(1, jdbc.queryForObject("""
                    select count(*) from notification
                    where recipient_id = ? and notification_type = 'SERVICE_HEALTH_ALERT'
                    """, Integer.class, fixture.administratorId()));
        });

        assertEquals(1, jdbc.queryForObject("""
                select count(*) from notification
                where recipient_id = ? and notification_type = 'SERVICE_HEALTH_ALERT'
                """, Integer.class, fixture.administratorId()));
        jdbc.update("""
                update municipal_api_request_metric
                set status_code = 200
                where municipality_id = ? and status_code = 500
                """, fixture.municipalityId());

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertEquals(1, jdbc.queryForObject("""
                        select count(*) from municipal_service_alert
                        where municipality_id = ? and component = 'API' and recovered_at is not null
                        """, Integer.class, fixture.municipalityId())));
        assertEquals(new BigDecimal("5.000"), jdbc.queryForObject("""
                select threshold_value from municipal_service_alert
                where municipality_id = ? and component = 'API'
                """, BigDecimal.class, fixture.municipalityId()));
    }
}
