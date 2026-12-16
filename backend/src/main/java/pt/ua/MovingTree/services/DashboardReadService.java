package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.domain.DashboardKpiCalculator;
import pt.ua.MovingTree.dtos.DashboardKpisResponse;
import pt.ua.MovingTree.dtos.HubDistributionResponse;
import pt.ua.MovingTree.dtos.RepairTimeResponse;
import pt.ua.MovingTree.exceptions.InvalidDashboardPeriodException;
import pt.ua.MovingTree.repositories.DashboardDataRepository;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.security.CallerGuard;

@Service
@Transactional
public class DashboardReadService {
    private final DashboardDataRepository dashboardRepository;
    private final HubRepository hubRepository;
    private final MunicipalRulesService municipalRulesService;
    private final CallerGuard callerGuard;
    private final DashboardKpiCalculator calculator;
    private final Clock clock;

    public DashboardReadService(
            DashboardDataRepository dashboardRepository,
            HubRepository hubRepository,
            MunicipalRulesService municipalRulesService,
            CallerGuard callerGuard,
            DashboardKpiCalculator calculator,
            Clock clock) {
        this.dashboardRepository = dashboardRepository;
        this.hubRepository = hubRepository;
        this.municipalRulesService = municipalRulesService;
        this.callerGuard = callerGuard;
        this.calculator = calculator;
        this.clock = clock;
    }

    public DashboardKpisResponse kpis(Instant from, Instant to, Long hubId) {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        validateHub(municipalityId, hubId);
        DashboardPeriod period = resolvePeriod(municipalityId, hubId, from, to);
        var rules = municipalRulesService.currentNow(municipalityId);
        return calculator.calculate(
                dashboardRepository.aggregate(municipalityId, hubId, period.from(), period.to()),
                dashboardRepository.tripsPerDay(municipalityId, hubId, period.from(), period.to()),
                rules.getAvailabilityTargetPercent(),
                period.from(),
                period.to());
    }

    public RepairTimeResponse repairTime(Instant from, Instant to, Long hubId) {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        validateHub(municipalityId, hubId);
        DashboardPeriod period = resolvePeriod(municipalityId, hubId, from, to);
        return calculator.repairTime(
                dashboardRepository.averageRepairTimeHours(
                        municipalityId, hubId, period.from(), period.to()),
                period.from(),
                period.to());
    }

    public List<HubDistributionResponse> hubDistribution(Long hubId) {
        Long municipalityId = callerGuard.requireMunicipalAdministrator();
        validateHub(municipalityId, hubId);
        return dashboardRepository.hubDistribution(municipalityId, hubId);
    }

    private DashboardPeriod resolvePeriod(
            Long municipalityId, Long hubId, Instant from, Instant to) {
        if ((from == null) != (to == null)) {
            throw new InvalidDashboardPeriodException("from and to must be provided together");
        }
        if (from != null) {
            if (!from.isBefore(to)) {
                throw new InvalidDashboardPeriodException("from must be earlier than to");
            }
            return new DashboardPeriod(from, to);
        }
        Instant now = clock.instant();
        Instant firstData = dashboardRepository.firstDataAt(municipalityId, hubId)
                .filter(earliest -> earliest.isBefore(now))
                .orElse(now);
        return new DashboardPeriod(firstData, now);
    }

    private void validateHub(Long municipalityId, Long hubId) {
        if (hubId != null && !hubRepository.existsByIdAndMunicipality_Id(hubId, municipalityId)) {
            throw new InvalidDashboardPeriodException("hubId must belong to the caller's municipality");
        }
    }

    private record DashboardPeriod(Instant from, Instant to) {
    }
}
