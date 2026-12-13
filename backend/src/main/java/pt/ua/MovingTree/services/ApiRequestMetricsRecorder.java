package pt.ua.MovingTree.services;

import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.repositories.MunicipalTechnicalDataRepository;

@Service
public class ApiRequestMetricsRecorder {
    private final MunicipalTechnicalDataRepository dashboardRepository;
    private final Clock clock;

    public ApiRequestMetricsRecorder(
            MunicipalTechnicalDataRepository dashboardRepository, Clock clock) {
        this.dashboardRepository = dashboardRepository;
        this.clock = clock;
    }

    @Transactional
    public void record(
            Long municipalityId, String method, String path, int statusCode, long latencyMs) {
        dashboardRepository.recordApiRequest(
                municipalityId, clock.instant(), method, path, statusCode, Math.max(0, latencyMs));
    }
}
