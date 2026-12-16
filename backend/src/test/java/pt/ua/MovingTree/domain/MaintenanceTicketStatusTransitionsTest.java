package pt.ua.MovingTree.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;

@DisplayName("Maintenance ticket status transitions")
class MaintenanceTicketStatusTransitionsTest {
    @ParameterizedTest(name = "{0} can advance to {1}")
    @MethodSource("validTransitions")
    @DisplayName("Allows only the next ticket status")
    void allowsSequentialTransitions(MaintenanceTicketStatus current, MaintenanceTicketStatus next) {
        assertTrue(MaintenanceTicketStatusTransitions.canTransition(current, next));
    }

    @ParameterizedTest(name = "{0} cannot jump to {1}")
    @MethodSource("invalidTransitions")
    @DisplayName("Rejects skipped and repeated ticket statuses")
    void rejectsInvalidTransitions(MaintenanceTicketStatus current, MaintenanceTicketStatus next) {
        assertFalse(MaintenanceTicketStatusTransitions.canTransition(current, next));
    }

    private static Stream<Arguments> validTransitions() {
        return Stream.of(
                Arguments.of(MaintenanceTicketStatus.OPEN, MaintenanceTicketStatus.IN_PROGRESS),
                Arguments.of(MaintenanceTicketStatus.IN_PROGRESS, MaintenanceTicketStatus.RESOLVED),
                Arguments.of(MaintenanceTicketStatus.RESOLVED, MaintenanceTicketStatus.CLOSED));
    }

    private static Stream<Arguments> invalidTransitions() {
        return Stream.of(
                Arguments.of(MaintenanceTicketStatus.OPEN, MaintenanceTicketStatus.RESOLVED),
                Arguments.of(MaintenanceTicketStatus.OPEN, MaintenanceTicketStatus.CLOSED),
                Arguments.of(MaintenanceTicketStatus.IN_PROGRESS, MaintenanceTicketStatus.OPEN),
                Arguments.of(MaintenanceTicketStatus.IN_PROGRESS, MaintenanceTicketStatus.CLOSED),
                Arguments.of(MaintenanceTicketStatus.RESOLVED, MaintenanceTicketStatus.OPEN),
                Arguments.of(MaintenanceTicketStatus.RESOLVED, MaintenanceTicketStatus.IN_PROGRESS),
                Arguments.of(MaintenanceTicketStatus.CLOSED, MaintenanceTicketStatus.OPEN),
                Arguments.of(MaintenanceTicketStatus.CLOSED, MaintenanceTicketStatus.IN_PROGRESS),
                Arguments.of(MaintenanceTicketStatus.CLOSED, MaintenanceTicketStatus.RESOLVED));
    }
}
