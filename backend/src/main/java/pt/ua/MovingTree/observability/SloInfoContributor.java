package pt.ua.MovingTree.observability;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.actuate.info.Info;
import org.springframework.boot.actuate.info.InfoContributor;
import org.springframework.stereotype.Component;
import pt.ua.MovingTree.config.DashboardHealthProperties;

@Component
public class SloInfoContributor implements InfoContributor {
    private final DashboardHealthProperties properties;

    public SloInfoContributor(DashboardHealthProperties properties) {
        this.properties = properties;
    }

    @Override
    public void contribute(Info.Builder builder) {
        Map<String, Object> slo = new LinkedHashMap<>();
        slo.put("windowSeconds", properties.window().toSeconds());
        slo.put("apiErrorRateThresholdPercent", properties.errorRateThresholdPercent());
        slo.put("telemetryDelayThresholdSeconds", properties.telemetryDelayThresholdSeconds());
        slo.put("authLatencyP95Seconds", new BigDecimal("1.5"));
        slo.put("readLatencyP95Seconds", new BigDecimal("0.3"));
        slo.put("readLatencyP99Seconds", new BigDecimal("0.8"));
        slo.put("writeLatencyP95Seconds", new BigDecimal("0.6"));
        slo.put("writeLatencyP99Seconds", new BigDecimal("1.5"));
        slo.put("telemetryDelaySeconds", new BigDecimal("60"));
        builder.withDetail("slo", slo);
    }
}
