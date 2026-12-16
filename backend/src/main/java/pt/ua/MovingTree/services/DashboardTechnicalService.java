package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.config.DashboardHealthProperties;
import pt.ua.MovingTree.domain.DashboardTechnicalCalculator;
import pt.ua.MovingTree.dtos.TechnicalMetricsResponse;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.repositories.MunicipalServiceAlertRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class DashboardTechnicalService {
    private final MunicipalTechnicalDataRepository dashboardRepository;
    private final MunicipalServiceAlertRepository alertRepository;
    private final DashboardHealthProperties properties;
    private final CallerGuard callerGuard;
    private final Clock clock;

    public DashboardTechnicalService(
            MunicipalTechnicalDataRepository dashboardRepository,
            MunicipalServiceAlertRepository alertRepository,
            DashboardHealthProperties properties,
            CallerGuard callerGuard,
            Clock clock) {
        this.dashboardRepository = dashboardRepository;
        this.alertRepository = alertRepository;
        this.properties = properties;
        this.callerGuard = callerGuard;
        this.clock = clock;
    }

    public TechnicalMetricsResponse current() {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        Instant to = clock.instant();
        Instant from = to.minus(properties.window());
        var metrics = dashboardRepository.technicalMetrics(municipalityId, from, to);
        var activeAlerts = alertRepository
                .findAllByMunicipality_IdAndRecoveredAtIsNullOrderByRaisedAtDescIdDesc(municipalityId)
                .stream()
                .map(alert -> new TechnicalMetricsResponse.AlertSummary(
                        alert.getId(),
                        alert.getComponent().name(),
                        alert.getThresholdValue(),
                        alert.getObservedValue(),
                        alert.getRaisedAt()))
                .toList();
        return DashboardTechnicalCalculator.calculate(from, to, metrics, properties, activeAlerts);
    }
}
