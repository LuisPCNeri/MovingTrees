package pt.ua.MovingTree.acceptance;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import pt.ua.MovingTree.support.PostgresIntegrationTest;

@CucumberContextConfiguration
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
    "reservation.scheduler.fixed-delay-ms=3600000",
    "maintenance.deadline-monitor.fixed-delay-ms=3600000",
    "dashboard.health.scheduler-delay-ms=3600000",
    "telemetry.stream.heartbeat-ms=3600000"
})
public class CucumberSpringConfiguration extends PostgresIntegrationTest {
}
