package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.entities.MunicipalServiceAlert;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.MunicipalServiceComponent;
import pt.ua.MovingTree.exceptions.DashboardAlertNotFoundException;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.repositories.MunicipalServiceAlertRepository;
import pt.ua.MovingTree.security.CallerGuard;
import pt.ua.MovingTree.config.DashboardHealthProperties;

import static org.junit.jupiter.api.Assertions.assertThrows;

@ExtendWith(MockitoExtension.class)
@DisplayName("Dashboard alert query service tests")
class DashboardAlertQueryServiceTest {
    @Mock
    private MunicipalServiceAlertRepository alertRepository;
    @Mock
    private MunicipalTechnicalDataRepository dashboardRepository;
    @Mock
    private CallerGuard callerGuard;

    @Test
    @DisplayName("Maps municipal alert details and recent errors")
    void mapsAlertDetails() {
        Municipality municipality = new Municipality("alert-query-test");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        MunicipalServiceAlert alert = new MunicipalServiceAlert(
                municipality, MunicipalServiceComponent.API,
                new BigDecimal("5.0"), new BigDecimal("10.0"),
                Instant.parse("2026-04-01T10:00:00Z"));
        ReflectionTestUtils.setField(alert, "id", 6L);
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(42L);
        when(alertRepository.findByIdAndMunicipality_Id(6L, 42L)).thenReturn(Optional.of(alert));
        when(dashboardRepository.recentApiErrors(
                org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(20))).thenReturn(List.of());

        var response = service().get(6L);

        assertEquals("API", response.component());
        assertEquals("DEGRADED", response.status());
        assertEquals(new BigDecimal("5.0"), response.thresholdValue());
        assertEquals(List.of(), response.recentErrors());
    }

    @Test
    @DisplayName("Hides an alert that does not belong to the caller's municipality")
    void hidesForeignAlert() {
        when(callerGuard.requireMunicipalAdministrator()).thenReturn(42L);
        when(alertRepository.findByIdAndMunicipality_Id(6L, 42L)).thenReturn(Optional.empty());

        assertThrows(DashboardAlertNotFoundException.class,
                () -> service().get(6L));
    }

    private DashboardAlertQueryService service() {
        return new DashboardAlertQueryService(
                alertRepository, dashboardRepository, callerGuard,
                new DashboardHealthProperties(
                        300, new BigDecimal("5.0"), new BigDecimal("60"), 60_000),
                Clock.fixed(Instant.parse("2026-04-01T10:00:00Z"), ZoneOffset.UTC));
    }
}
