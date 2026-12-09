package pt.ua.MovingTree.services;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineNotificationRepository;

@DisplayName("In-app maintenance deadline notifications")
class InAppMaintenanceDeadlineNotifierTest {
    private final MaintenanceDeadlineNotificationRepository notificationRepository =
            mock(MaintenanceDeadlineNotificationRepository.class);
    private final InAppMaintenanceDeadlineNotifier notifier =
            new InAppMaintenanceDeadlineNotifier(notificationRepository);

    @ParameterizedTest(name = "{0} notification identifies the ticket and remaining time")
    @MethodSource("notificationCases")
    @DisplayName("Notification identifies the ticket and time remaining")
    @Requirement("MT-46")
    void includesTicketReferenceAndRemainingTime(
            MaintenanceDeadlineNotificationType type, Duration remaining, String expectedTimeText) {
        MaintenanceTicket ticket = mock(MaintenanceTicket.class);
        Municipality municipality = mock(Municipality.class);
        AppUser operator = mock(AppUser.class);
        when(ticket.getId()).thenReturn(42L);
        when(ticket.getMunicipality()).thenReturn(municipality);
        when(municipality.getId()).thenReturn(17L);
        when(operator.getId()).thenReturn(23L);

        notifier.notify(operator, ticket, type, remaining);

        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(notificationRepository).insertIfAbsent(
                eq(17L), eq(42L), eq(23L), eq(type.name()), message.capture(), eq(remaining.getSeconds()));
        assertTrue(message.getValue().contains("#42"));
        assertTrue(message.getValue().contains(expectedTimeText));
    }

    private static Stream<Arguments> notificationCases() {
        return Stream.of(
                Arguments.of(
                        MaintenanceDeadlineNotificationType.APPROACHING, Duration.ofHours(12), "12h"),
                Arguments.of(
                        MaintenanceDeadlineNotificationType.OVERDUE, Duration.ofHours(-3), "overdue by 3h"));
    }
}
