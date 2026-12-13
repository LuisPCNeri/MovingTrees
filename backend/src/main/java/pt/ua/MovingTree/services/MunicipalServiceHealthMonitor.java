package pt.ua.MovingTree.services;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.config.DashboardHealthProperties;
import pt.ua.MovingTree.domain.DashboardHealthEvaluator;
import pt.ua.MovingTree.entities.MunicipalServiceAlert;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.MunicipalServiceComponent;
import pt.ua.MovingTree.repositories.MunicipalServiceAlertRepository;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;

@Service
@Transactional
public class MunicipalServiceHealthMonitor {
    private final MunicipalTechnicalDataRepository dashboardRepository;
    private final MunicipalServiceAlertRepository alertRepository;
    private final MunicipalityRepository municipalityRepository;
    private final MunicipalServiceHealthNotifier notifier;
    private final DashboardHealthProperties properties;
    private final Clock clock;

    public MunicipalServiceHealthMonitor(
            MunicipalTechnicalDataRepository dashboardRepository,
            MunicipalServiceAlertRepository alertRepository,
            MunicipalityRepository municipalityRepository,
            MunicipalServiceHealthNotifier notifier,
            DashboardHealthProperties properties,
            Clock clock) {
        this.dashboardRepository = dashboardRepository;
        this.alertRepository = alertRepository;
        this.municipalityRepository = municipalityRepository;
        this.notifier = notifier;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${dashboard.health.scheduler-delay-ms:60000}")
    public void checkMunicipalities() {
        Instant checkedAt = clock.instant();
        Instant from = checkedAt.minus(properties.window());
        List<Municipality> municipalities = municipalityRepository.findAll();
        for (Municipality municipality : municipalities) {
            var sample = dashboardRepository.technicalMetrics(municipality.getId(), from, checkedAt);
            synchronize(
                    municipality, MunicipalServiceComponent.API,
                    properties.errorRateThresholdPercent(), sample.errorRatePercent(),
                    DashboardHealthEvaluator.errorRateExceeded(
                            sample.errorRatePercent(), properties.errorRateThresholdPercent()),
                    checkedAt);
            synchronize(
                    municipality, MunicipalServiceComponent.TELEMETRY,
                    properties.telemetryDelayThresholdSeconds(), sample.averageTelemetryDelaySeconds(),
                    DashboardHealthEvaluator.telemetryDelayExceeded(
                            sample.averageTelemetryDelaySeconds(),
                            properties.telemetryDelayThresholdSeconds()),
                    checkedAt);
        }
    }

    private void synchronize(
            Municipality municipality,
            MunicipalServiceComponent component,
            BigDecimal threshold,
            BigDecimal observed,
            boolean exceeded,
            Instant checkedAt) {
        var active = alertRepository.findFirstByMunicipality_IdAndComponentAndRecoveredAtIsNull(
                municipality.getId(), component);
        if (exceeded) {
            MunicipalServiceAlert alert = active
                    .map(existing -> {
                        existing.observe(observed, checkedAt);
                        return alertRepository.save(existing);
                    })
                    .orElseGet(() -> alertRepository.saveAndFlush(new MunicipalServiceAlert(
                            municipality, component, threshold, observed, checkedAt)));
            if (active.isEmpty()) {
                notifier.notifyAdministrators(alert);
            }
        } else {
            active.ifPresent(alert -> {
                alert.recover(checkedAt);
                alertRepository.save(alert);
            });
        }
    }
}
