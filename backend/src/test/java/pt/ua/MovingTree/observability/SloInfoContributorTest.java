package pt.ua.MovingTree.observability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.info.Info;
import pt.ua.MovingTree.config.DashboardHealthProperties;

@DisplayName("SLO info contributor tests")
class SloInfoContributorTest {
    @Test
    @DisplayName("Publishes SLO thresholds in actuator info")
    void publishesSloThresholds() {
        Info.Builder builder = new Info.Builder();
        new SloInfoContributor(new DashboardHealthProperties(
                300, new BigDecimal("5.0"), new BigDecimal("60"), 60_000)).contribute(builder);

        Map<String, Object> slo = (Map<String, Object>) builder.build().getDetails().get("slo");
        assertEquals(300L, slo.get("windowSeconds"));
        assertEquals(new BigDecimal("1.5"), slo.get("authLatencyP95Seconds"));
        assertEquals(new BigDecimal("60"), slo.get("telemetryDelaySeconds"));
        assertTrue(slo.containsKey("readLatencyP99Seconds"));
    }
}
