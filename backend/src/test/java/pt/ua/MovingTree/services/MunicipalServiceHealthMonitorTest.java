package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import pt.ua.MovingTree.config.DashboardHealthProperties;
import pt.ua.MovingTree.entities.MunicipalServiceAlert;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.MunicipalServiceComponent;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;
import pt.ua.MovingTree.repositories.MunicipalServiceAlertRepository;
import pt.ua.MovingTree.repositories.MunicipalityRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("Municipal service health monitor tests")
class MunicipalServiceHealthMonitorTest {
    @Mock
    private MunicipalTechnicalDataRepository dashboardRepository;
    @Mock
    private MunicipalServiceAlertRepository alertRepository;
    @Mock
    private MunicipalityRepository municipalityRepository;
    @Mock
    private MunicipalServiceHealthNotifier notifier;

    @Test
    @DisplayName("Degrades at the threshold, notifies once, and recovers when the error rate falls")
    @Requirement("MT-51")
    void notifiesOncePerDegradedPeriodAndRecovers() {
        Instant now = Instant.parse("2026-04-01T10:00:00Z");
        Municipality municipality = new Municipality("health-monitor-test");
        ReflectionTestUtils.setField(municipality, "id", 42L);
        MunicipalServiceAlert activeAlert = new MunicipalServiceAlert(
                municipality, MunicipalServiceComponent.API,
                new BigDecimal("5.0"), new BigDecimal("5.0"), now);
        ReflectionTestUtils.setField(activeAlert, "id", 77L);
        when(municipalityRepository.findAll()).thenReturn(List.of(municipality));
        AtomicInteger sampleNumber = new AtomicInteger();
        when(dashboardRepository.technicalMetrics(
                org.mockito.ArgumentMatchers.eq(42L),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(now)))
                .thenAnswer(invocation -> {
                    BigDecimal errorRate = sampleNumber.getAndIncrement() == 2
                            ? BigDecimal.ZERO : new BigDecimal("5.00");
                    return new MunicipalTechnicalDataRepository.TechnicalSample(
                            20, BigDecimal.TEN, new BigDecimal("20"), errorRate, BigDecimal.TEN);
                });
        when(alertRepository.findFirstByMunicipality_IdAndComponentAndRecoveredAtIsNull(
                42L, MunicipalServiceComponent.API))
                .thenReturn(Optional.empty(), Optional.of(activeAlert), Optional.of(activeAlert), Optional.empty());
        when(alertRepository.findFirstByMunicipality_IdAndComponentAndRecoveredAtIsNull(
                42L, MunicipalServiceComponent.TELEMETRY))
                .thenReturn(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        when(alertRepository.saveAndFlush(org.mockito.ArgumentMatchers.any(MunicipalServiceAlert.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(alertRepository.save(activeAlert)).thenReturn(activeAlert);
        MunicipalServiceHealthMonitor monitor = new MunicipalServiceHealthMonitor(
                dashboardRepository, alertRepository, municipalityRepository, notifier,
                new DashboardHealthProperties(
                        300, new BigDecimal("5.0"), new BigDecimal("60"), 60_000),
                Clock.fixed(now, ZoneOffset.UTC));

        monitor.checkMunicipalities();
        monitor.checkMunicipalities();
        verify(notifier, times(1)).notifyAdministrators(any(MunicipalServiceAlert.class));
        monitor.checkMunicipalities();
        assertNotNull(activeAlert.getRecoveredAt());
        monitor.checkMunicipalities();

        verify(notifier, times(2)).notifyAdministrators(any(MunicipalServiceAlert.class));
    }

    @Test
    @DisplayName("Marks the municipality degraded when telemetry delay reaches its threshold")
    void degradesAtTelemetryDelayThreshold() {
        Instant now = Instant.parse("2026-04-01T10:00:00Z");
        Municipality municipality = new Municipality("telemetry-health-test");
        ReflectionTestUtils.setField(municipality, "id", 43L);
        when(municipalityRepository.findAll()).thenReturn(List.of(municipality));
        when(dashboardRepository.technicalMetrics(
                org.mockito.ArgumentMatchers.eq(43L),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.eq(now)))
                .thenReturn(new MunicipalTechnicalDataRepository.TechnicalSample(
                        20, BigDecimal.TEN, new BigDecimal("20"), BigDecimal.ZERO, new BigDecimal("60.00")));
        when(alertRepository.findFirstByMunicipality_IdAndComponentAndRecoveredAtIsNull(
                43L, MunicipalServiceComponent.API)).thenReturn(Optional.empty());
        when(alertRepository.findFirstByMunicipality_IdAndComponentAndRecoveredAtIsNull(
                43L, MunicipalServiceComponent.TELEMETRY)).thenReturn(Optional.empty());
        when(alertRepository.saveAndFlush(any(MunicipalServiceAlert.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        MunicipalServiceHealthMonitor monitor = new MunicipalServiceHealthMonitor(
                dashboardRepository, alertRepository, municipalityRepository, notifier,
                new DashboardHealthProperties(
                        300, new BigDecimal("5.0"), new BigDecimal("60"), 60_000),
                Clock.fixed(now, ZoneOffset.UTC));

        monitor.checkMunicipalities();

        verify(notifier).notifyAdministrators(org.mockito.ArgumentMatchers.argThat(
                alert -> alert.getComponent() == MunicipalServiceComponent.TELEMETRY));
    }
}
