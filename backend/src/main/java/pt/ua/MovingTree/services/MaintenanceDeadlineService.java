package pt.ua.MovingTree.services;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.repositories.MaintenanceSlaRuleRepository;

@Service
@Transactional(readOnly = true)
public class MaintenanceDeadlineService {
    private static final Map<MaintenanceTicketSeverity, Duration> DEFAULT_DEADLINES = Map.of(
            MaintenanceTicketSeverity.LOW, Duration.ofHours(72),
            MaintenanceTicketSeverity.MEDIUM, Duration.ofHours(24),
            MaintenanceTicketSeverity.HIGH, Duration.ofHours(8),
            MaintenanceTicketSeverity.CRITICAL, Duration.ofHours(2));

    private final MaintenanceSlaRuleRepository ruleRepository;
    private final Clock clock;

    public MaintenanceDeadlineService(MaintenanceSlaRuleRepository ruleRepository, Clock clock) {
        this.ruleRepository = ruleRepository;
        this.clock = clock;
    }

    public Instant deadlineFor(Long municipalityId, MaintenanceTicketSeverity severity) {
        Duration deadline = ruleRepository.findByMunicipality_IdAndSeverity(municipalityId, severity)
                .map(rule -> Duration.ofHours(rule.getDeadlineHours()))
                .orElse(DEFAULT_DEADLINES.get(severity));
        return clock.instant().plus(deadline);
    }
}
