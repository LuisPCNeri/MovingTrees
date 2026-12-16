package pt.ua.MovingTree.services;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.getxray.xray.junit.customjunitxml.annotations.Requirement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import pt.ua.MovingTree.entities.AppUser;
import pt.ua.MovingTree.entities.MaintenanceTicket;
import pt.ua.MovingTree.entities.Municipality;
import pt.ua.MovingTree.enums.AppUserRole;
import pt.ua.MovingTree.enums.AppUserStatus;
import pt.ua.MovingTree.enums.MaintenanceDeadlineNotificationType;
import pt.ua.MovingTree.enums.MaintenanceTicketStatus;
import pt.ua.MovingTree.repositories.AppUserRepository;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineNotificationRepository;
import pt.ua.MovingTree.repositories.MaintenanceDeadlineTicketRepository;

@DisplayName("Maintenance deadline monitor")
class MaintenanceDeadlineMonitorTest {
    private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");
    private static final long MUNICIPALITY_ID = 17L;
    private static final long TICKET_ID = 42L;
    private static final long OPERATOR_ID = 23L;

    private final MaintenanceDeadlineTicketRepository ticketRepository =
            mock(MaintenanceDeadlineTicketRepository.class);
    private final AppUserRepository userRepository = mock(AppUserRepository.class);
    private final MaintenanceDeadlineNotificationRepository notificationRepository =
            mock(MaintenanceDeadlineNotificationRepository.class);
    private final MaintenanceDeadlineNotifier notifier = mock(MaintenanceDeadlineNotifier.class);
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final MaintenanceDeadlineMonitor monitor = new MaintenanceDeadlineMonitor(
            ticketRepository, userRepository, notificationRepository, notifier, clock);

    @Test
    @DisplayName("Sends approaching or overdue notice according to remaining time")
    @Requirement("MT-46")
    void notifiesAccordingToDeadlineWindow() {
        MaintenanceTicket approaching = ticket(MaintenanceTicketStatus.OPEN, NOW.plus(Duration.ofHours(12)));
        MaintenanceTicket overdue = ticket(MaintenanceTicketStatus.IN_PROGRESS, NOW.minus(Duration.ofHours(3)));
        AppUser operator = mock(AppUser.class);
        when(operator.getId()).thenReturn(OPERATOR_ID);
        when(ticketRepository.findByStatusNotAndDeadlineLessThanEqualOrderByDeadlineAscIdAsc(
                        MaintenanceTicketStatus.CLOSED, NOW.plus(Duration.ofHours(24))))
                .thenReturn(List.of(approaching, overdue));
        when(userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                        MUNICIPALITY_ID, AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE))
                .thenReturn(List.of(operator));

        monitor.notifyDeadlineRisks(NOW);

        verify(notifier).notify(operator, approaching, MaintenanceDeadlineNotificationType.APPROACHING,
                Duration.ofHours(12));
        verify(notifier).notify(operator, overdue, MaintenanceDeadlineNotificationType.OVERDUE,
                Duration.ofHours(-3));
    }

    @Test
    @DisplayName("Does not repeat a deadline notification on later scheduler runs")
    @Requirement("MT-46")
    void doesNotRepeatExistingNotification() {
        MaintenanceTicket ticket = ticket(MaintenanceTicketStatus.OPEN, NOW.plus(Duration.ofHours(1)));
        AppUser operator = mock(AppUser.class);
        when(operator.getId()).thenReturn(OPERATOR_ID);
        when(ticketRepository.findByStatusNotAndDeadlineLessThanEqualOrderByDeadlineAscIdAsc(
                        MaintenanceTicketStatus.CLOSED, NOW.plus(Duration.ofHours(24))))
                .thenReturn(List.of(ticket));
        when(userRepository.findAllByMunicipality_IdAndRoleAndStatusOrderByNameAscIdAsc(
                        MUNICIPALITY_ID, AppUserRole.FLEET_OPERATOR, AppUserStatus.ACTIVE))
                .thenReturn(List.of(operator));
        AtomicBoolean notificationExists = new AtomicBoolean();
        when(notificationRepository.existsByTicket_IdAndRecipient_IdAndType(
                        TICKET_ID, OPERATOR_ID, MaintenanceDeadlineNotificationType.APPROACHING))
                .thenAnswer(invocation -> notificationExists.get());

        monitor.notifyDeadlineRisks(NOW);
        notificationExists.set(true);
        monitor.notifyDeadlineRisks(NOW.plusSeconds(60));

        verify(notifier).notify(operator, ticket, MaintenanceDeadlineNotificationType.APPROACHING,
                Duration.ofHours(1));
    }

    @Test
    @DisplayName("Ignores closed tickets during deadline checks")
    @Requirement("MT-46")
    void ignoresClosedTickets() {
        MaintenanceTicket closed = ticket(MaintenanceTicketStatus.CLOSED, NOW.minus(Duration.ofHours(1)));
        when(ticketRepository.findByStatusNotAndDeadlineLessThanEqualOrderByDeadlineAscIdAsc(
                        MaintenanceTicketStatus.CLOSED, NOW.plus(Duration.ofHours(24))))
                .thenReturn(List.of(closed));

        monitor.notifyDeadlineRisks(NOW);

        verify(notifier, never()).notify(
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any(),
                org.mockito.ArgumentMatchers.any());
    }

    private MaintenanceTicket ticket(MaintenanceTicketStatus status, Instant deadline) {
        MaintenanceTicket ticket = mock(MaintenanceTicket.class);
        Municipality municipality = mock(Municipality.class);
        when(municipality.getId()).thenReturn(MUNICIPALITY_ID);
        when(ticket.getId()).thenReturn(TICKET_ID);
        when(ticket.getMunicipality()).thenReturn(municipality);
        when(ticket.getStatus()).thenReturn(status);
        when(ticket.getDeadline()).thenReturn(deadline);
        return ticket;
    }
}
