package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pt.ua.MovingTree.entities.MaintenanceSlaRule;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.MaintenanceTicketSeverity;
import pt.ua.MovingTree.repositories.MaintenanceSlaRuleRepository;

@DisplayName("Maintenance deadline rules")
class MaintenanceDeadlineServiceTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final long MUNICIPALITY_ID = 17L;

    private final MaintenanceSlaRuleRepository ruleRepository = mock(MaintenanceSlaRuleRepository.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final MaintenanceDeadlineService service = new MaintenanceDeadlineService(ruleRepository, clock);

    @ParameterizedTest(name = "{0} severity uses its default repair deadline")
    @MethodSource("defaultDeadlines")
    @DisplayName("Severity determines the default repair deadline")
    @Requirement("MT-46")
    void severityDeterminesDefaultDeadline(MaintenanceTicketSeverity severity, long expectedHours) {
        when(ruleRepository.findByMunicipality_IdAndSeverity(MUNICIPALITY_ID, severity))
                .thenReturn(Optional.empty());

        assertEquals(NOW.plusSeconds(expectedHours * 3600), service.deadlineFor(MUNICIPALITY_ID, severity));
    }

    @Test
    @DisplayName("Municipal service rule overrides the default repair deadline")
    @Requirement("MT-46")
    void municipalityOverrideTakesPrecedence() {
        MaintenanceSlaRule override =
                new MaintenanceSlaRule(new Municipality("Deadline Municipality"), MaintenanceTicketSeverity.HIGH, 3);
        when(ruleRepository.findByMunicipality_IdAndSeverity(MUNICIPALITY_ID, MaintenanceTicketSeverity.HIGH))
                .thenReturn(Optional.of(override));

        assertEquals(NOW.plusSeconds(3 * 3600L),
                service.deadlineFor(MUNICIPALITY_ID, MaintenanceTicketSeverity.HIGH));
    }

    private static Stream<Arguments> defaultDeadlines() {
        return Stream.of(
                Arguments.of(MaintenanceTicketSeverity.LOW, 72L),
                Arguments.of(MaintenanceTicketSeverity.MEDIUM, 24L),
                Arguments.of(MaintenanceTicketSeverity.HIGH, 8L),
                Arguments.of(MaintenanceTicketSeverity.CRITICAL, 2L));
    }
}
