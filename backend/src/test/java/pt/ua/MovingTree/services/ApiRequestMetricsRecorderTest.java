package pt.ua.MovingTree.services;

import static org.mockito.Mockito.verify;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;

@ExtendWith(MockitoExtension.class)
@DisplayName("API request metrics recorder tests")
class ApiRequestMetricsRecorderTest {
    @Mock
    private MunicipalTechnicalDataRepository dashboardRepository;
    @Test
    @DisplayName("Records the API request with its municipal identity")
    void recordsRequestWithMunicipalityIdentity() {
        Instant now = Instant.parse("2026-04-01T10:00:00Z");
        ApiRequestMetricsRecorder recorder = new ApiRequestMetricsRecorder(
                dashboardRepository, Clock.fixed(now, ZoneOffset.UTC));

        recorder.record(42L, "GET", "/dashboard/technical", 503, 27);

        verify(dashboardRepository).recordApiRequest(
                42L, now, "GET", "/dashboard/technical", 503, 27);
    }
}
