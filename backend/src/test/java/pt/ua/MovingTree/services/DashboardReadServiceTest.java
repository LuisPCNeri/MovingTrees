package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.domain.DashboardKpiCalculator;
import pt.ua.MovingTree.dtos.HubDistributionResponse;
import pt.ua.MovingTree.entities.MunicipalRuleVersion;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.repositories.DashboardDataRepository;
import pt.ua.MovingTree.repositories.HubRepository;
import pt.ua.MovingTree.security.CallerGuard;

@ExtendWith(MockitoExtension.class)
@DisplayName("Dashboard read service tests")
class DashboardReadServiceTest {
    private static final Instant NOW = Instant.parse("2026-04-01T10:00:00Z");
    @Mock
    private DashboardDataRepository dashboardRepository;
    @Mock
    private HubRepository hubRepository;
    @Mock
    private MunicipalRulesService rulesService;
    @Mock
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Maps repository hub counts into the municipality distribution")
    void mapsHubDistributionCounts() {
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(42L);
        when(hubRepository.existsByIdAndMunicipality_Id(2L, 42L)).thenReturn(true);
        when(dashboardRepository.hubDistribution(42L, 2L))
                .thenReturn(List.of(new HubDistributionResponse(2L, "Central Hub", 7)));
        DashboardReadService service = service();

        assertEquals(List.of(new HubDistributionResponse(2L, "Central Hub", 7)),
                service.hubDistribution(2L));
    }

    @Test
    @DisplayName("Uses the municipal availability target when calculating the KPIs")
    void usesCurrentMunicipalAvailabilityTarget() {
        Municipality municipality = new Municipality("kpi-target-test");
        MunicipalRuleVersion rules = new MunicipalRuleVersion(
                municipality, 1, Instant.EPOCH, 120, 25, 15, null, null,
                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, 90);
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(42L);
        when(dashboardRepository.aggregate(42L, null, NOW.minusSeconds(3600), NOW))
                .thenReturn(new DashboardDataRepository.ServiceAggregate(
                        1, java.math.BigDecimal.ZERO, new java.math.BigDecimal("3060"),
                        new java.math.BigDecimal("3600")));
        when(dashboardRepository.tripsPerDay(42L, null, NOW.minusSeconds(3600), NOW)).thenReturn(List.of());
        when(rulesService.currentNow(42L)).thenReturn(rules);

        var response = service().kpis(NOW.minusSeconds(3600), NOW, null);

        assertEquals(90, response.availabilityTargetPercent());
        assertEquals(false, response.availabilityTargetMet());
    }

    private DashboardReadService service() {
        return new DashboardReadService(
                dashboardRepository, hubRepository, rulesService, callerGuard,
                new DashboardKpiCalculator(), Clock.fixed(NOW, ZoneOffset.UTC));
    }
}
