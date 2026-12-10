package pt.ua.MovingTree.services;

import java.time.Instant;
import java.util.List;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.dtos.DashboardAlertDetailsResponse;
import pt.ua.MovingTree.dtos.RecentApiErrorResponse;
import pt.ua.MovingTree.config.DashboardHealthProperties;
import pt.ua.MovingTree.entities.MunicipalServiceAlert;
import pt.ua.MovingTree.enums.MunicipalServiceComponent;
import pt.ua.MovingTree.exceptions.DashboardAlertNotFoundException;
import pt.ua.MovingTree.repositories.MunicipalServiceAlertRepository;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional(readOnly = true)
public class DashboardAlertQueryService {
    private static final int RECENT_ERROR_LIMIT = 20;
    private final MunicipalServiceAlertRepository alertRepository;
    private final MunicipalTechnicalDataRepository dashboardRepository;
    private final CallerGuard callerGuard;
    private final DashboardHealthProperties healthProperties;
    private final Clock clock;

    public DashboardAlertQueryService(
            MunicipalServiceAlertRepository alertRepository,
            MunicipalTechnicalDataRepository dashboardRepository,
            CallerGuard callerGuard,
            DashboardHealthProperties healthProperties,
            Clock clock) {
        this.alertRepository = alertRepository;
        this.dashboardRepository = dashboardRepository;
        this.callerGuard = callerGuard;
        this.healthProperties = healthProperties;
        this.clock = clock;
    }

    public DashboardAlertDetailsResponse get(Long alertId) {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        MunicipalServiceAlert alert = alertRepository.findByIdAndMunicipality_Id(alertId, municipalityId)
                .orElseThrow(() -> new DashboardAlertNotFoundException(alertId));
        Instant to = clock.instant();
        List<RecentApiErrorResponse> errors = alert.getComponent() == MunicipalServiceComponent.API
                ? dashboardRepository.recentApiErrors(
                        municipalityId, to.minus(healthProperties.window()), to, RECENT_ERROR_LIMIT)
                : List.of();
        return new DashboardAlertDetailsResponse(
                alert.getId(),
                alert.getComponent().name(),
                alert.getRecoveredAt() == null ? "DEGRADED" : "RECOVERED",
                alert.getThresholdValue(),
                alert.getObservedValue(),
                alert.getRaisedAt(),
                alert.getLastCheckedAt(),
                alert.getRecoveredAt(),
                errors);
    }
}
